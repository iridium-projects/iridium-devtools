package cc.asylum.iridium.openapi.generator.model;

import cc.asylum.forgery.model.TypeRef;

import java.util.List;

/**
 * Model describing a single HTTP operation belonging to a generated API interface.
 */
public record ApiOperationModel(
    String operationId,
    String methodName,
    String httpMethod,
    String fullPath,
    String relativePath,
    String summary,
    String description,
    List<String> tags,
    boolean deprecated,
    boolean blocking,
    boolean producesXml,
    TypeRef returnType,
    List<ApiParameterModel> parameters,
    ApiRequestBodyModel requestBody,
    List<ApiResponseModel> responses) {

  /**
   * Returns a copy of this operation with its interface-relative path set.
   */
  public ApiOperationModel withRelativePath(final String path) {
    return new ApiOperationModel(
        operationId,
        methodName,
        httpMethod,
        fullPath,
        path,
        summary,
        description,
        tags,
        deprecated,
        blocking,
        producesXml,
        returnType,
        parameters,
        requestBody,
        responses);
  }
}
