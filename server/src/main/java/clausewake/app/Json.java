package clausewake.app;

import clausewake.compare.Report;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.EnumFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Writes reports as JSON. Names of kinds and levels are in lower case. */
final class Json {
  /** Raised when a field is renamed or removed. */
  static final int FORMAT = 1;

  static final ObjectMapper MAPPER =
      JsonMapper.builder().enable(EnumFeature.WRITE_ENUMS_TO_LOWERCASE).build();

  private Json() {}

  static ObjectNode tree(Report report, String oldFile, String newFile) {
    ObjectNode root = MAPPER.createObjectNode();
    root.put("format", FORMAT);
    root.put("version", Main.VERSION);
    root.put("oldFile", oldFile);
    root.put("newFile", newFile);
    root.setAll((ObjectNode) MAPPER.valueToTree(report));
    return root;
  }

  static byte[] bytes(Report report, String oldFile, String newFile)
      throws JsonProcessingException {
    return MAPPER.writeValueAsBytes(tree(report, oldFile, newFile));
  }
}
