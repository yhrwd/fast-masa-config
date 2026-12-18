package fastui.yure.client.message;

import fastui.yure.config.QuickMessage;
import fastui.yure.config.QuickMessageTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;

/** 统一处理快捷消息的聊天与指令发送。 */
public final class QuickMessageSender {
    private QuickMessageSender() {
    }

    public static boolean send(QuickMessage message) {
        return message != null && send(message.content());
    }

    public static boolean send(String content) {
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener connection = client.getConnection();
        if (content == null || content.isBlank() || client.player == null || client.level == null || connection == null) {
            return false;
        }
        content = QuickMessageTemplate.resolve(content, context(client));
        boolean command = isCommand(content);
        String payload = command ? content.substring(1) : content;
        if (payload.isBlank()) {
            return false;
        }
        int limit = lengthLimit(content);
        if (content.length() > limit) {
            client.player.sendSystemMessage(Component.translatable("fast-masa-config.gui.quick_messages.too_long", limit));
            return false;
        }
        if (command) {
            connection.sendCommand(payload);
        } else {
            connection.sendChat(content);
        }
        return true;
    }

    public static int lengthLimit(String content) {
        return isCommand(content) ? SharedConstants.MAX_USER_INPUT_COMMAND_LENGTH : SharedConstants.MAX_CHAT_LENGTH;
    }

    public static String preview(String content) {
        Minecraft client = Minecraft.getInstance();
        return client.player == null || client.level == null ? content : QuickMessageTemplate.resolve(content, context(client));
    }

    public static boolean isCommand(String content) {
        return content != null && content.startsWith("/");
    }

    private static QuickMessageTemplate.Context context(Minecraft client) {
        var player = client.player;
        var position = player.blockPosition();
        var precise = player.position();
        return new QuickMessageTemplate.Context(player.getName().getString(), position.getX(), position.getY(),
                position.getZ(), precise.x, precise.y, precise.z, client.level.dimension().identifier().toString());
    }
}
