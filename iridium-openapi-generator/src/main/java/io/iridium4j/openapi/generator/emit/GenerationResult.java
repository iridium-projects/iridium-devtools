package io.iridium4j.openapi.generator.emit;

/**
 * Summary counts returned after running {@link OpenApiGenerator#generate}.
 */
public record GenerationResult(int serverInterfaces, int clientInterfaces, int models) {
}
