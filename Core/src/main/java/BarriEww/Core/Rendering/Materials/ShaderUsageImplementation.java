package BarriEww.Core.Rendering.Materials;

import BarriEww.Core.Rendering.Bindings.BindingLayoutDescription;
import BarriEww.Core.Rendering.Bindings.ShaderStage;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @note ThreadSafety: Immutable value; safe to share across threads.
 * One compiled implementation of a material purpose: its stage programs, interface version, layout
 * and the resources reflection proved it uses.
 */
public final class ShaderUsageImplementation {
    private final MaterialPurpose m_purpose;
    private final List<ShaderStageProgram> m_stage_programs;
    private final long m_interface_version;
    private final BindingLayoutDescription m_binding_layout;
    private final List<ShaderResourceRequirement> m_resource_requirements;

    /**
     * @param MaterialPurpose purpose Material purpose this implementation serves
     * @param List<ShaderStageProgram> stagePrograms Compiled stage programs
     * @param long interfaceVersion Shader interface version; positive and matching the layout
     * @param BindingLayoutDescription bindingLayout Descriptor layout of this implementation
     * @param List<ShaderResourceRequirement> resourceRequirements Reflected resource requirements
     * @throws IllegalArgumentException When stages are inconsistent with the purpose or the layout
     *         interface version differs
     */
    public ShaderUsageImplementation(MaterialPurpose purpose,
                                     List<ShaderStageProgram> stagePrograms,
                                     long interfaceVersion,
                                     BindingLayoutDescription bindingLayout,
                                     List<ShaderResourceRequirement> resourceRequirements) {
        Objects.requireNonNull(purpose, "purpose");
        if (interfaceVersion <= 0L) {
            throw new IllegalArgumentException(
                    "interfaceVersion must be positive: " + interfaceVersion);
        }
        Objects.requireNonNull(bindingLayout, "bindingLayout");
        if (bindingLayout.getInterfaceVersion() != interfaceVersion) {
            throw new IllegalArgumentException(
                    "Binding layout interface version differs from the implementation");
        }
        List<ShaderStageProgram> copiedPrograms = List.copyOf(
                Objects.requireNonNull(stagePrograms, "stagePrograms"));
        Set<ShaderStage> observedStages = new HashSet<>();
        for (ShaderStageProgram program : copiedPrograms) {
            if (!observedStages.add(program.getStage())) {
                throw new IllegalArgumentException(
                        "Duplicate stage program: " + program.getStage());
            }
        }
        if (purpose == MaterialPurpose.COMPUTE) {
            if (observedStages.size() != 1 || !observedStages.contains(ShaderStage.COMPUTE)) {
                throw new IllegalArgumentException(
                        "A compute implementation carries exactly one compute program");
            }
        } else {
            if (!observedStages.contains(ShaderStage.VERTEX)
                    || observedStages.contains(ShaderStage.COMPUTE)) {
                throw new IllegalArgumentException(
                        "A graphics implementation needs a vertex program and no compute stage");
            }
        }
        m_purpose = purpose;
        m_stage_programs = copiedPrograms;
        m_interface_version = interfaceVersion;
        m_binding_layout = bindingLayout;
        m_resource_requirements = List.copyOf(
                Objects.requireNonNull(resourceRequirements, "resourceRequirements"));
    }

    /**
     * @return MaterialPurpose Purpose this implementation serves
     */
    public MaterialPurpose getPurpose() {
        return m_purpose;
    }

    /**
     * @return List<ShaderStageProgram> Immutable compiled stage programs
     */
    public List<ShaderStageProgram> getStagePrograms() {
        return m_stage_programs;
    }

    /**
     * @return long Shader interface version
     */
    public long getInterfaceVersion() {
        return m_interface_version;
    }

    /**
     * @return BindingLayoutDescription Descriptor layout
     */
    public BindingLayoutDescription getBindingLayout() {
        return m_binding_layout;
    }

    /**
     * @return List<ShaderResourceRequirement> Immutable reflected requirements
     */
    public List<ShaderResourceRequirement> getResourceRequirements() {
        return m_resource_requirements;
    }
}
