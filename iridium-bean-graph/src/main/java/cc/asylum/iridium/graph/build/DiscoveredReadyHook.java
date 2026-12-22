package cc.asylum.iridium.graph.build;

import cc.asylum.iridium.graph.metadata.ReadyHookDescriptor;

record DiscoveredReadyHook(ReadyHookDescriptor descriptor, String registrar, String source) {
}
