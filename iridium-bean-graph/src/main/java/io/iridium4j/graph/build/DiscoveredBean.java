package io.iridium4j.graph.build;

import io.iridium4j.graph.metadata.BeanDescriptor;

record DiscoveredBean(BeanDescriptor descriptor, String registrar, String source) {
}
