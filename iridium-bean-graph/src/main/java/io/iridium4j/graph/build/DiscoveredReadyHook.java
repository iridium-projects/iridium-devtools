package io.iridium4j.graph.build;

import io.iridium4j.graph.metadata.ReadyHookDescriptor;

record DiscoveredReadyHook(ReadyHookDescriptor descriptor, String registrar, String source) {
}
