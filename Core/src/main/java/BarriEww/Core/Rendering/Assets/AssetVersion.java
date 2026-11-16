package BarriEww.Core.Rendering.Assets;

import java.util.List;
import java.util.Objects;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One complete published asset version: its exact reference, its content and the exact versions it
 * depends on. Dependencies are never resolved again at runtime.
 */
public final class AssetVersion {
    private final AssetVersionReference m_reference;
    private final AssetContent m_content;
    private final List<AssetVersionReference> m_dependencies;

    /**
     * @param AssetVersionReference reference Exact version this value describes
     * @param AssetContent content Decoded content of that version
     * @param List<AssetVersionReference> dependencies Complete selected dependency versions
     * @throws IllegalArgumentException When a dependency repeats or names the asset itself
     */
    public AssetVersion(AssetVersionReference reference, AssetContent content,
                        List<AssetVersionReference> dependencies) {
        m_reference = Objects.requireNonNull(reference, "reference");
        m_content = Objects.requireNonNull(content, "content");
        List<AssetVersionReference> copiedDependencies = List.copyOf(
                Objects.requireNonNull(dependencies, "dependencies"));
        if (copiedDependencies.contains(reference)) {
            throw new IllegalArgumentException("An asset version cannot depend on itself");
        }
        if (copiedDependencies.size() != copiedDependencies.stream().distinct().count()) {
            throw new IllegalArgumentException("Dependency versions must be unique");
        }
        m_dependencies = copiedDependencies;
    }

    /**
     * @return AssetVersionReference Exact version reference
     */
    public AssetVersionReference getReference() {
        return m_reference;
    }

    /**
     * @return AssetContent Decoded content
     */
    public AssetContent getContent() {
        return m_content;
    }

    /**
     * @return List<AssetVersionReference> Immutable selected dependency versions
     */
    public List<AssetVersionReference> getDependencies() {
        return m_dependencies;
    }
}
