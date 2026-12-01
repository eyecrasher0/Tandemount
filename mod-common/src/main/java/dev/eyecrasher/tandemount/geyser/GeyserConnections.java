/* SPDX-License-Identifier: GPL-3.0-only */
package dev.eyecrasher.tandemount.geyser;

import java.lang.reflect.Method;
import java.util.UUID;

public final class GeyserConnections {
    private final Object api;
    private final Method connectionByUuid, pipeline, pipelineChannel, active, localAddress, remoteAddress;

    public GeyserConnections(Class<?> apiType) throws ReflectiveOperationException {
        api = apiType.getMethod("api").invoke(null);
        connectionByUuid = apiType.getMethod("connectionByUuid", UUID.class);
        Class<?> channel = Class.forName("io.netty.channel.Channel", false, apiType.getClassLoader());
        pipeline = channel.getMethod("pipeline");
        pipelineChannel = pipeline.getReturnType().getMethod("channel");
        active = channel.getMethod("isActive");
        localAddress = channel.getMethod("localAddress");
        remoteAddress = channel.getMethod("remoteAddress");
    }

    public boolean matches(UUID player, Object serverChannel) {
        try {
            Object connection = connectionByUuid.invoke(api, player);
            if (connection == null) return false;
            Object downstream = connection.getClass().getMethod("getDownstream").invoke(connection);
            if (downstream == null) return false;
            Object session = downstream.getClass().getMethod("getSession").invoke(downstream);
            Object clientChannel = session.getClass().getMethod("getChannel").invoke(session);
            serverChannel = pipelineChannel.invoke(pipeline.invoke(serverChannel));
            clientChannel = pipelineChannel.invoke(pipeline.invoke(clientChannel));
            if (!Boolean.TRUE.equals(active.invoke(serverChannel)) || !Boolean.TRUE.equals(active.invoke(clientChannel)))
                return false;
            Object local = localAddress.invoke(serverChannel), remote = remoteAddress.invoke(serverChannel);
            return local != null && remote != null && local.equals(remoteAddress.invoke(clientChannel))
                    && remote.equals(localAddress.invoke(clientChannel));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }
}
