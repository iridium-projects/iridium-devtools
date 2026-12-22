package cc.asylum.iridium.openapi.generator.config;

/**
 * Shared OpenAPI vendor-extension keys, media tokens, and generator defaults.
 */
public final class VendorExtensions {

  public static final String IRIDIUM_BLOCKING = "x-iridium-blocking";
  public static final String BLOCKING = "x-blocking";
  public static final String IRIDIUM_ESCAPE_HTML = "x-iridium-escape-html";
  public static final String ESCAPE_HTML = "x-escape-html";
  public static final String IRIDIUM_NOT_BLANK = "x-iridium-not-blank";
  public static final String NOT_BLANK = "x-not-blank";
  public static final String IRIDIUM_FORMATS = "x-iridium-formats";

  public static final String JSON_MEDIA_TYPE = "application/json";
  public static final String XML_MEDIA_TYPE = "application/xml";
  public static final String XML_MEDIA_TOKEN = "xml";
  public static final String EMAIL_FORMAT = "email";

  public static final String DEFAULT_BASE_PACKAGE = "cc.asylum.iridium.generated";
  public static final String DEFAULT_API_SUBPACKAGE = "api";
  public static final String DEFAULT_MODEL_SUBPACKAGE = "model";
  public static final String DEFAULT_INTERFACE_SUFFIX = "Api";
  public static final String DEFAULT_GROUP_NAME = "Default";
  public static final String DEFAULT_CLIENT_URL = "http://localhost:8080";
  public static final String CLIENT_INTERFACE_SUFFIX = "Client";

  private VendorExtensions() {
  }
}
