package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.EnumSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class ChatAppend extends Module {
    public static ChatAppend INSTANCE;

    // ========== 与 Punctuation 联动的标志 ==========
    public static boolean ignoreNextMessage = false;

    public enum Mode {
        Custom,
        Bot,
        Meteor
    }

    public enum BypassToggle {
        Disable,
        Enable
    }

    private final EnumSetting<Mode> mode = this.add(new EnumSetting<>("Mode", Mode.Custom));

    private final StringSetting customSuffix = this.add(new StringSetting("Text", "我已被吓哭o(╥﹏╥)o",
            () -> mode.getValue() == Mode.Custom));

    private final SliderSetting randomLength = this.add(new SliderSetting("Length", 3.0, 1.0, 16.0, 1.0,
            () -> mode.getValue() == Mode.Bot));

    private final EnumSetting<BypassToggle> bypassEnabled = this.add(new EnumSetting<>("Bypass-Enabled", BypassToggle.Disable,
            () -> mode.getValue() == Mode.Bot || mode.getValue() == Mode.Meteor));

    private final StringSetting bypassPrefixes = this.add(new StringSetting("Bypass-Prefixes", ";",
            () -> (mode.getValue() == Mode.Bot || mode.getValue() == Mode.Meteor) && bypassEnabled.getValue() == BypassToggle.Enable));

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHANUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    public ChatAppend() {
        super("ChatAppend", Category.Misc);
        this.setChinese("消息后缀");
        INSTANCE = this;
    }

    /**
     * 由 MixinClientPlayNetworkHandler 在发送聊天消息前直接调用，
     * 不依赖 EventBus，保证模块开启时一定生效。
     */
    public String modifyMessage(String message) {
        // Punctuation 等模块标记的消息不追加后缀
        if (ignoreNextMessage) {
            ignoreNextMessage = false;
            return message;
        }
        if (message == null || message.isEmpty()) {
            return message;
        }
        switch (mode.getValue()) {
            case Custom:
                return handleCustomMode(message);
            case Bot:
                return handleBotMode(message);
            case Meteor:
                return handleMeteorMode(message);
            default:
                return message;
        }
    }

    private boolean bypassed(String message) {
        if (bypassEnabled.getValue() != BypassToggle.Enable) {
            return false;
        }
        String prefixesStr = bypassPrefixes.getValue();
        List<String> prefixes = Arrays.stream(prefixesStr.split(","))
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .collect(Collectors.toList());
        for (String prefix : prefixes) {
            if (message.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    // Custom 模式：固定后缀，跳过命令
    private String handleCustomMode(String message) {
        if (message.startsWith("/") || message.startsWith("!") ||
                message.startsWith("$") || message.startsWith("#")) {
            return message;
        }
        String suffix = customSuffix.getValue();
        if (!message.endsWith(suffix)) {
            return message + " " + suffix;
        }
        return message;
    }

    // Bot 模式：随机字母数字后缀，长度可调
    private String handleBotMode(String message) {
        if (bypassed(message)) {
            return message;
        }
        int len = randomLength.getValueInt();
        if (len > 0) {
            StringBuilder randomSuffix = new StringBuilder(" <");
            for (int i = 0; i < len; i++) {
                randomSuffix.append(ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length())));
            }
            randomSuffix.append(">");
            return message + randomSuffix;
        }
        return message;
    }

    // Meteor 模式：固定三位随机数字后缀（格式：" (123)"）
    private String handleMeteorMode(String message) {
        if (bypassed(message)) {
            return message;
        }
        int num = RANDOM.nextInt(1000);
        return message + " (" + String.format("%03d", num) + ")";
    }
}
