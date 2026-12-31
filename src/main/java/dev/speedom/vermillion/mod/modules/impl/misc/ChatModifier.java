package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;

import java.security.SecureRandom;

public class ChatModifier extends Module {
    public static ChatModifier INSTANCE;

    /** 由 Punctuation 等模块标记的消息不追加前后缀 */
    public static boolean ignoreNextMessage = false;

    public final StringSetting prefix = this.add(new StringSetting("Prefix", ">").setChinese("前缀"));
    public final StringSetting suffix = this.add(new StringSetting("Suffix", "|Vermillion").setChinese("后缀"));
    public final BooleanSetting randomSuffix = this.add(new BooleanSetting("RandomSuffix", false).setChinese("随机后缀"));

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHANUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int RANDOM_SUFFIX_LENGTH = 3;

    public ChatModifier() {
        super("ChatModifier", Category.Misc);
        this.setChinese("聊天修改");
        INSTANCE = this;
    }

    /**
     * 由 MixinClientPlayNetworkHandler 在发送聊天消息前调用。
     */
    public String modifyMessage(String message) {
        if (ignoreNextMessage) {
            ignoreNextMessage = false;
            return message;
        }
        if (message == null || message.isEmpty()) {
            return message;
        }
        if (message.startsWith("/") || message.startsWith("!")
                || message.startsWith("$") || message.startsWith("#")) {
            return message;
        }

        String prefixValue = this.prefix.getValue();
        String suffixValue = this.suffix.getValue();
        if (prefixValue == null) {
            prefixValue = "";
        }
        if (suffixValue == null) {
            suffixValue = "";
        }
        if (this.randomSuffix.getValue()) {
            StringBuilder random = new StringBuilder(suffixValue);
            for (int i = 0; i < RANDOM_SUFFIX_LENGTH; i++) {
                random.append(ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length())));
            }
            suffixValue = random.toString();
        }

        String result = message;
        if (!prefixValue.isEmpty() && !result.startsWith(prefixValue)) {
            result = prefixValue + result;
        }
        if (!suffixValue.isEmpty() && !result.endsWith(suffixValue)) {
            result = result + suffixValue;
        }
        return result;
    }
}
