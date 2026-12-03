package com.defspacemine.snapshotpvp.lobby;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

final class PerViewerGlowPacketSender {

    private static final byte GLOWING_FLAG = 0x40;

    private final JavaPlugin plugin;
    private PacketAccess packetAccess;
    private boolean unavailable;

    PerViewerGlowPacketSender(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    void setGlowing(Player viewer, Player target, boolean glowing) {
        if (unavailable || viewer.equals(target)) return;

        try {
            if (packetAccess == null) packetAccess = new PacketAccess(viewer);
            packetAccess.send(viewer, target, glowing);
        } catch (
            ReflectiveOperationException
            | SecurityException
            | IllegalArgumentException
            | InaccessibleObjectException exception
        ) {
            unavailable = true;
            plugin
                .getLogger()
                .log(
                    Level.SEVERE,
                    "Per-viewer containment glow packets are unavailable; " +
                        "player outlines will remain disabled.",
                    exception
                );
        }
    }

    private static final class PacketAccess {

        private final Object sharedFlagsAccessor;
        private final Method entityDataGetter;
        private final Method entityDataValueGetter;
        private final Method dataValueFactory;
        private final Constructor<?> packetConstructor;
        private final Method getHandle;
        private final Field playerConnection;
        private final Method sendPacket;

        private PacketAccess(Player samplePlayer)
            throws ReflectiveOperationException {
            Class<?> entityClass = Class.forName(
                "net.minecraft.world.entity.Entity"
            );
            Class<?> accessorClass = Class.forName(
                "net.minecraft.network.syncher.EntityDataAccessor"
            );
            Class<?> entityDataClass = Class.forName(
                "net.minecraft.network.syncher.SynchedEntityData"
            );
            Class<?> dataValueClass = Class.forName(
                "net.minecraft.network.syncher.SynchedEntityData$DataValue"
            );
            Class<?> packetClass = Class.forName(
                "net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket"
            );

            sharedFlagsAccessor = findSharedFlagsAccessor(
                entityClass,
                accessorClass
            );
            entityDataGetter = entityClass.getMethod("getEntityData");
            entityDataValueGetter = entityDataClass.getMethod(
                "get",
                accessorClass
            );
            dataValueFactory = findDataValueFactory(
                dataValueClass,
                accessorClass
            );
            packetConstructor = packetClass.getConstructor(
                int.class,
                List.class
            );
            getHandle = samplePlayer.getClass().getMethod("getHandle");
            Object handle = getHandle.invoke(samplePlayer);
            playerConnection = findField(handle.getClass(), "connection");
            Object connection = playerConnection.get(handle);
            sendPacket = findSendMethod(connection.getClass(), packetClass);
        }

        private void send(
            Player viewer,
            Player target,
            boolean glowing
        ) throws ReflectiveOperationException {
            Object targetHandle = getHandle.invoke(target);
            Object entityData = entityDataGetter.invoke(targetHandle);
            byte flags = ((Number) entityDataValueGetter.invoke(
                entityData,
                sharedFlagsAccessor
            )).byteValue();
            byte updatedFlags = glowing
                ? (byte) (flags | GLOWING_FLAG)
                : (byte) (flags & ~GLOWING_FLAG);
            Object dataValue = dataValueFactory.invoke(
                null,
                sharedFlagsAccessor,
                updatedFlags
            );
            Object packet = packetConstructor.newInstance(
                target.getEntityId(),
                List.of(dataValue)
            );

            Object viewerHandle = getHandle.invoke(viewer);
            Object connection = playerConnection.get(viewerHandle);
            sendPacket.invoke(connection, packet);
        }

        private static Object findSharedFlagsAccessor(
            Class<?> entityClass,
            Class<?> accessorClass
        ) throws ReflectiveOperationException {
            Method getId = findAccessorIdMethod(accessorClass);
            for (Field field : entityClass.getDeclaredFields()) {
                if (
                    !Modifier.isStatic(field.getModifiers()) ||
                    !accessorClass.isAssignableFrom(field.getType())
                ) continue;
                field.setAccessible(true);
                Object accessor = field.get(null);
                if (((Number) getId.invoke(accessor)).intValue() == 0) {
                    return accessor;
                }
            }
            throw new NoSuchFieldException(
                "Shared entity flags accessor (metadata id 0)"
            );
        }

        private static Method findAccessorIdMethod(Class<?> accessorClass)
            throws NoSuchMethodException {
            for (String methodName : List.of("id", "getId")) {
                try {
                    return accessorClass.getMethod(methodName);
                } catch (NoSuchMethodException ignored) {
                    // Try the next known accessor naming convention.
                }
            }
            throw new NoSuchMethodException(
                "EntityDataAccessor id method (id or getId)"
            );
        }

        private static Method findDataValueFactory(
            Class<?> dataValueClass,
            Class<?> accessorClass
        ) throws NoSuchMethodException {
            for (Method method : dataValueClass.getMethods()) {
                if (
                    Modifier.isStatic(method.getModifiers()) &&
                    method.getName().equals("create") &&
                    method.getParameterCount() == 2 &&
                    method.getParameterTypes()[0].isAssignableFrom(
                        accessorClass
                    )
                ) return method;
            }
            throw new NoSuchMethodException(
                "SynchedEntityData.DataValue.create"
            );
        }

        private static Field findField(
            Class<?> type,
            String name
        ) throws NoSuchFieldException {
            for (
                Class<?> current = type;
                current != null;
                current = current.getSuperclass()
            ) {
                try {
                    Field field = current.getDeclaredField(name);
                    field.setAccessible(true);
                    return field;
                } catch (NoSuchFieldException ignored) {
                    // Continue through the superclass hierarchy.
                }
            }
            throw new NoSuchFieldException(name);
        }

        private static Method findSendMethod(
            Class<?> connectionClass,
            Class<?> packetClass
        ) throws NoSuchMethodException {
            for (Method method : connectionClass.getMethods()) {
                if (
                    method.getName().equals("send") &&
                    method.getParameterCount() == 1 &&
                    method.getParameterTypes()[0].isAssignableFrom(
                        packetClass
                    )
                ) return method;
            }
            throw new NoSuchMethodException(
                "Server player connection packet send method"
            );
        }
    }
}
