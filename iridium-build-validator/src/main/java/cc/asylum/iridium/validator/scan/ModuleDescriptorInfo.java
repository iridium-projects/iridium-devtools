package cc.asylum.iridium.validator.scan;

import java.util.List;

/**
 * Parsed {@code META-INF/iridium/{module,component,extension}.properties}
 * descriptor discovered on the application classpath.
 *
 * @param kind     descriptor kind ({@code module}, {@code component}, or {@code extension})
 * @param group    Maven group coordinate
 * @param name     Maven artifact name
 * @param provides slot provided by a component, or {@code null}
 * @param requires slots required by this module/component/extension
 * @param source   JAR or directory containing the descriptor
 */
public record ModuleDescriptorInfo(
  String kind,
  String group,
  String name,
  String provides,
  List<String> requires,
  String source
) {
  /**
   * Normalizes {@code requires} to an immutable list.
   */
  public ModuleDescriptorInfo {
    requires = requires == null ? List.of() : List.copyOf(requires);
  }

  /**
   * Returns a human-readable coordinate label.
   *
   * @return {@code group:name}
   */
  public String coordinates() {
    if (group == null || group.isBlank()) {
      return name == null ? source : name;
    }
    return group + ":" + name;
  }
}
