package cc.asylum.iridium.graph.build;

import cc.asylum.iridium.graph.metadata.BeanDescriptor;

record DiscoveredBean(BeanDescriptor descriptor, String registrar, String source) {
}
