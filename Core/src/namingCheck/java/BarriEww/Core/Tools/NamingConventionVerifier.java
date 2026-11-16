package BarriEww.Core.Tools;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * @note ThreadSafety: Not thread-safe. One instance owns the compiler task it creates and must
 * be used from the calling thread only.
 * Verifies spec §1.1 naming rules for project-owned Java declarations by parsing source with
 * the JDK compiler Tree API, so comments and string literals cannot produce results.
 */
public final class NamingConventionVerifier {

    private static final List<String> m_banned_abbreviations = List.of(
            "Ffm", "Gpu", "Cmd", "Ctx", "Buf", "Desc", "Mgr", "Impl");

    private final List<Path> m_source_roots;
    private final List<String> m_violations = new ArrayList<>();

    /**
     * @note ThreadSafety: Construction only stores configuration; parsing happens in verify().
     * Creates a verifier for the given source roots.
     *
     * @param List<Path> sourceRoots Roots whose {@code .java} files are inspected
     */
    public NamingConventionVerifier(List<Path> sourceRoots) {
        m_source_roots = List.copyOf(sourceRoots);
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Parses every source root and collects naming violations.
     *
     * @return int Number of violations collected
     * @throws IOException When a source file cannot be read by the file manager
     */
    public int verify() throws IOException {
        JavaCompiler javaCompiler = ToolProvider.getSystemJavaCompiler();
        if (javaCompiler == null) {
            throw new IllegalStateException(
                    "A JDK is required to run the naming verifier; no system compiler found");
        }
        List<Path> sourcePaths = collectSourcePaths();
        try (StandardJavaFileManager fileManager = javaCompiler.getStandardFileManager(
                null, Locale.ROOT, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> compilationUnits =
                    fileManager.getJavaFileObjectsFromPaths(sourcePaths);
            JavacTask compilationTask = (JavacTask) javaCompiler.getTask(
                    null, fileManager, null,
                    List.of("-proc:none", "-Xlint:none"), null, compilationUnits);
            Trees trees = Trees.instance(compilationTask);
            SourcePositions sourcePositions = trees.getSourcePositions();
            for (CompilationUnitTree compilationUnit : compilationTask.parse()) {
                Path sourcePath = Path.of(compilationUnit.getSourceFile().toUri());
                compilationUnit.accept(
                        new DeclarationScanner(sourcePath, compilationUnit, sourcePositions), null);
            }
        }
        m_violations.sort(Comparator.naturalOrder());
        return m_violations.size();
    }

    /**
     * @note ThreadSafety: Not thread-safe (see class note).
     * Prints the accumulated violations in a stable order.
     */
    public void reportViolations() {
        for (String violation : m_violations) {
            System.out.println(violation);
        }
        System.out.println("java naming violations: " + m_violations.size());
    }

    private List<Path> collectSourcePaths() throws IOException {
        List<Path> sourcePaths = new ArrayList<>();
        for (Path sourceRoot : m_source_roots) {
            if (!Files.isDirectory(sourceRoot)) {
                throw new IOException("Naming source root does not exist: " + sourceRoot);
            }
            try (Stream<Path> pathStream = Files.walk(sourceRoot)) {
                pathStream.filter(path -> path.toString().endsWith(".java"))
                        .sorted()
                        .forEach(sourcePaths::add);
            }
        }
        return sourcePaths;
    }

    /**
     * @note ThreadSafety: Not thread-safe; one instance belongs to one compilation unit.
     * Scanner that checks declarations against the naming rules.
     */
    private final class DeclarationScanner extends TreeScanner<Void, Void> {

        private final Path m_source_path;
        private final CompilationUnitTree m_compilation_unit;
        private final SourcePositions m_source_positions;
        private int m_class_depth;
        private boolean m_is_inside_method;
        private Tree.Kind m_enclosing_class_kind = Tree.Kind.CLASS;

        private DeclarationScanner(Path sourcePath, CompilationUnitTree compilationUnit,
                                   SourcePositions sourcePositions) {
            m_source_path = sourcePath;
            m_compilation_unit = compilationUnit;
            m_source_positions = sourcePositions;
        }

        @Override
        public Void visitClass(ClassTree classTree, Void unused) {
            checkTypeName(classTree, classTree.getSimpleName().toString());
            m_class_depth++;
            Tree.Kind previousClassKind = m_enclosing_class_kind;
            m_enclosing_class_kind = classTree.getKind();
            Void result = super.visitClass(classTree, unused);
            m_enclosing_class_kind = previousClassKind;
            m_class_depth--;
            return result;
        }

        @Override
        public Void visitMethod(MethodTree methodTree, Void unused) {
            String methodName = methodTree.getName().toString();
            boolean isConstructor = methodName.equals("<init>")
                    || methodName.equals(m_enclosing_type_name);
            if (!isConstructor) {
                checkMethodName(methodTree, methodName);
            }
            boolean wasInsideMethod = m_is_inside_method;
            m_is_inside_method = true;
            Void result = super.visitMethod(methodTree, unused);
            m_is_inside_method = wasInsideMethod;
            return result;
        }

        @Override
        public Void visitLambdaExpression(
                com.sun.source.tree.LambdaExpressionTree lambdaExpressionTree, Void unused) {
            boolean wasInsideMethod = m_is_inside_method;
            m_is_inside_method = true;
            Void result = super.visitLambdaExpression(lambdaExpressionTree, unused);
            m_is_inside_method = wasInsideMethod;
            return result;
        }

        @Override
        public Void visitVariable(VariableTree variableTree, Void unused) {
            String identifier = variableTree.getName().toString();
            if (isEnumConstant(variableTree)) {
                // Enum constants are members too, but their required spelling is UPPER_SNAKE_CASE.
                return super.visitVariable(variableTree, unused);
            }
            if (identifier.startsWith("m_") || identifier.startsWith("g_")) {
                if (!hasSmallSnakeSuffix(identifier)) {
                    addViolation(variableTree, identifier,
                            "member name must continue with small_snake after its prefix");
                }
            } else if (m_class_depth > 0 && !m_is_inside_method) {
                addViolation(variableTree, identifier,
                        "member field must use the m_small_snake prefix");
            } else if (!hasLowerCamelCaseShape(identifier)) {
                addViolation(variableTree, identifier,
                        "local variable or parameter must be lowerCamelCase without underscores");
            }
            return super.visitVariable(variableTree, unused);
        }

        private boolean isEnumConstant(VariableTree variableTree) {
            if (m_enclosing_class_kind != Tree.Kind.ENUM) {
                return false;
            }
            if (!(variableTree.getInitializer() instanceof com.sun.source.tree.NewClassTree
                    newClassTree)) {
                return false;
            }
            return newClassTree.getIdentifier().toString()
                    .endsWith(m_enclosing_type_name);
        }

        private boolean hasSmallSnakeSuffix(String identifier) {
            String suffix = identifier.substring(2);
            return !suffix.isEmpty()
                    && suffix.equals(suffix.toLowerCase(Locale.ROOT))
                    && !suffix.startsWith("_")
                    && !suffix.endsWith("_");
        }

        private boolean hasLowerCamelCaseShape(String identifier) {
            return !identifier.isEmpty()
                    && identifier.indexOf('_') < 0
                    && Character.isLowerCase(identifier.charAt(0));
        }

        private void checkTypeName(ClassTree classTree, String identifier) {
            if (identifier.isEmpty()) {
                // Anonymous classes carry no declared name; nothing to verify.
                return;
            }
            boolean isPascalCase = !identifier.isEmpty()
                    && Character.isUpperCase(identifier.charAt(0))
                    && identifier.indexOf('_') < 0;
            if (!isPascalCase) {
                addViolation(classTree, identifier,
                        "type name must be PascalCase without underscores");
                return;
            }
            m_enclosing_type_name = identifier;
            reportBannedAbbreviation(classTree, identifier);
        }

        private void checkMethodName(MethodTree methodTree, String identifier) {
            if (!hasLowerCamelCaseShape(identifier)) {
                addViolation(methodTree, identifier,
                        "method name must be lowerCamelCase without underscores");
                return;
            }
            reportBannedAbbreviation(methodTree, identifier);
        }

        private void reportBannedAbbreviation(Tree tree, String identifier) {
            for (String identifierSegment : splitIdentifierSegments(identifier)) {
                for (String bannedAbbreviation : m_banned_abbreviations) {
                    if (identifierSegment.equals(bannedAbbreviation)) {
                        addViolation(tree, identifier,
                                "identifier must not abbreviate " + bannedAbbreviation);
                        return;
                    }
                }
            }
        }

        private List<String> splitIdentifierSegments(String identifier) {
            List<String> segments = new ArrayList<>();
            for (String underscoreSegment : identifier.split("_")) {
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                        .compile("[A-Z]+(?![a-z])|[A-Z][a-z0-9]*|[a-z0-9]+")
                        .matcher(underscoreSegment);
                while (matcher.find()) {
                    segments.add(matcher.group());
                }
            }
            return segments;
        }

        private void addViolation(Tree tree, String identifier, String message) {
            if (m_allowed_identifiers.contains(identifier)) {
                return;
            }
            long startPosition = m_source_positions.getStartPosition(m_compilation_unit, tree);
            long lineNumber = startPosition < 0
                    ? 0
                    : m_compilation_unit.getLineMap().getLineNumber(startPosition);
            long columnNumber = startPosition < 0
                    ? 0
                    : m_compilation_unit.getLineMap().getColumnNumber(startPosition);
            m_violations.add(m_source_path + ":" + lineNumber + ":" + columnNumber + ": "
                    + identifier + ": " + message);
        }
    }

    private String m_enclosing_type_name = "";
    private static final java.util.Set<String> m_allowed_identifiers = new java.util.HashSet<>();

    /**
     * @note ThreadSafety: Must run before verify(); writes process-wide configuration once.
     * Loads identifiers that external wire layouts fix.
     *
     * @param Path allowlistPath JSON file with an allowedIdentifiers array
     */
    static void loadAllowlist(Path allowlistPath) throws IOException {
        if (!Files.isRegularFile(allowlistPath)) {
            throw new IOException("Naming allowlist does not exist: " + allowlistPath);
        }
        String allowlistText = Files.readString(allowlistPath, StandardCharsets.UTF_8);
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"([A-Za-z_][A-Za-z0-9_]*)\"")
                .matcher(allowlistText);
        while (matcher.find()) {
            m_allowed_identifiers.add(matcher.group(1));
        }
    }

    /**
     * @note ThreadSafety: Stateless entry point; each call owns its verifier instance.
     * Runs the verifier over the given source roots.
     *
     * @param String[] arguments One argument per source root
     */
    public static void main(String[] arguments) throws IOException {
        if (arguments.length == 0) {
            System.err.println(
                    "usage: NamingConventionVerifier <allowlistJson> <sourceRoot> [<sourceRoot>...]");
            System.exit(2);
            return;
        }
        loadAllowlist(Path.of(arguments[0]));
        List<Path> sourceRoots = new ArrayList<>();
        for (int argumentIndex = 1; argumentIndex < arguments.length; argumentIndex++) {
            sourceRoots.add(Path.of(arguments[argumentIndex]));
        }
        NamingConventionVerifier verifier = new NamingConventionVerifier(sourceRoots);
        int violationCount = verifier.verify();
        verifier.reportViolations();
        System.exit(violationCount == 0 ? 0 : 1);
    }
}
