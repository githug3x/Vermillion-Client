package dev.speedom.vermillion.mod.modules.impl.misc;

import dev.speedom.vermillion.api.events.eventbus.EventListener;
import dev.speedom.vermillion.api.events.impl.UpdateEvent;
import dev.speedom.vermillion.mod.modules.Module;
import dev.speedom.vermillion.mod.modules.settings.impl.BooleanSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.SliderSetting;
import dev.speedom.vermillion.mod.modules.settings.impl.StringSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

public class AutoSex extends Module {
    public final SliderSetting delay = new SliderSetting("Delay", 3, 0, 20, 1).setChinese("延迟");
    public final BooleanSetting whisperMode = new BooleanSetting("WhisperMode", false).setChinese("私聊模式");
    public final StringSetting targetPlayer = new StringSetting("TargetPlayer", "").setChinese("目标玩家");
    public final StringSetting whisperCmd = new StringSetting("WhisperCmd", "msg").setChinese("私聊命令");
    public final BooleanSetting commandMode = new BooleanSetting("CommandMode", false).setChinese("命令模式");
    private final List<String> messages = new ArrayList<>();
    private final Random random = Random.create();
    private boolean isEnabled = false;
    private long lastSendTime = 0;

    public AutoSex() {
        super("AutoSex", "自动性骚扰", Category.Misc);
        setChinese("自动性骚扰");
        addSetting(delay);
        addSetting(whisperMode);
        addSetting(targetPlayer);
        addSetting(whisperCmd);
        addSetting(commandMode);

        messages.add("主人不要留了~都给我吧~");
        messages.add("主人这就不行了吗~");
        messages.add("爸爸~小狗还想要~");
        messages.add("还想要主人的大鸡巴~");
        messages.add("主人~快来调教狗狗");
        messages.add("狗狗的小骚穴已经没有水了~主人~");
        messages.add("主人~母狗已经饥渴难耐了");
        messages.add("想被主人的大鸡巴狠狠的后入~");
        messages.add("想和爸爸做一天一夜的爱~");
        messages.add("狗狗想和主人生好多主人的宝宝~");
        messages.add("主人快点吧精液一丝不留的给我吧~");
        messages.add("母狗想被爸爸无死角猛操~");
        messages.add("想被爸爸操到失去意识");
        messages.add("想被爸爸操到淫水四射");
        messages.add("狗狗好喜欢爸爸");
        messages.add("爸爸也要喜欢我呦~");
        messages.add("爸爸不想动也没关系 狗狗可以自己坐在主人的大肉棒上面");
        messages.add("主人想和我玩什么姿势都可以");
        messages.add("后入");
        messages.add("骑乘");
        messages.add("口交");
        messages.add("足交");
        messages.add("还可以去不同的场景");
        messages.add("被下春药的妻子");
        messages.add("无能的丈夫");
        messages.add("昏迷的妻子");
        messages.add("野外露出");
        messages.add("火锅店露出");
        messages.add("这些玩腻了的话还可以Cosplay");
        messages.add("狗狗可以穿上");
        messages.add("性格护士");
        messages.add("开档黑丝");
        messages.add("白色水手服");
        messages.add("蜘蛛侠");
        messages.add("修女服");
        messages.add("女外卖员");
        messages.add("供爸爸食用");
        messages.add("一想到能被操到浑身无力 淫水四射");
        messages.add("就激动的想现在就把跳蛋塞到小穴里面");
        messages.add("幻想着被爸爸用大肉棒疼爱");
        messages.add("心里就充满的对主人的爱");
        messages.add("我的心里已经放不下别人了");
        messages.add("心里只能装的下对主人的爱");
        messages.add("沉甸甸的 只有我直接知道");
        messages.add("我知道 对于我来说");
        messages.add("我只是主人的飞机杯");
        messages.add("但是即便是只当主人的飞机杯 性压抑的工具");
        messages.add("我也非常满足");
        messages.add("我就想主人用完的避孕套");
        messages.add("用完就丢");
        messages.add("想在主人的大肉棒之下");
        messages.add("就这样幸福的做一辈子爱");
    }

    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            sendTip("错误：未进入游戏");
            toggle();
            return;
        }
        // 私聊模式校验
        if (whisperMode.getValue() && targetPlayer.getValue().trim().isEmpty()) {
            sendTip("错误：私聊需填写目标玩家");
            toggle();
            return;
        }

        isEnabled = true;
        lastSendTime = System.currentTimeMillis();
        sendTip("自动性骚扰已启动");
    }

    @Override
    public void onDisable() {
        isEnabled = false;
        sendTip("自动性骚扰已停止");
    }

    @EventListener
    public void onUpdate(UpdateEvent event) {
        if (!isEnabled) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.getNetworkHandler() == null) return;

        long now = System.currentTimeMillis();
        long delayMs = (long) (delay.getValue() * 1000);
        if (now - lastSendTime < delayMs) return;

        try {
            String msg = messages.get(random.nextInt(messages.size()));
            String finalContent;

            if (whisperMode.getValue()) {
                finalContent = "/" + whisperCmd.getValue().trim() + " " + targetPlayer.getValue().trim() + " " + msg;
            } else {
                finalContent = msg;
            }

            if (whisperMode.getValue() || commandMode.getValue()) {
                String cmdContent = finalContent.startsWith("/") ? finalContent.substring(1) : finalContent;
                mc.getNetworkHandler().sendChatCommand(cmdContent);
            } else {
                mc.getNetworkHandler().sendChatMessage(finalContent);
            }

            lastSendTime = now;
        } catch (Exception e) {
            sendTip("发送失败：" + e.getMessage());
        }
    }


    private void sendTip(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("[性骚扰] " + text), false);
        }
    }
}
