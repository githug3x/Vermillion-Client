package dev.speedom.vermillion.api.utils.player;

/**
 * ElytraHelper 的纯逻辑判定规则，便于单元测试。
 */
public final class ElytraAvoidRules {
    private ElytraAvoidRules() {
    }

    /**
     * 从候选偏航角中挑选绕障方向。
     * offsets 为相对基准航向的角度（offsets[0] 必须是 0，表示正前方），clearances 为对应探测距离。
     *
     * @return 0 表示直飞；负值向左偏航，正值向右偏航
     */
    public static int chooseSteer(int[] offsets, double[] clearances, double threshold) {
        if (offsets == null || clearances == null || offsets.length == 0
                || offsets.length != clearances.length) {
            return 0;
        }
        if (clearances[0] >= threshold) {
            return 0;
        }
        // 优先选择偏航最小的可通行方向
        for (int i = 1; i < offsets.length; ++i) {
            if (clearances[i] >= threshold) {
                return offsets[i];
            }
        }
        // 全部不可通行：只有明显更空的一侧才值得尝试，否则交给爬升处理
        int best = 0;
        for (int i = 1; i < clearances.length; ++i) {
            if (clearances[i] > clearances[best]) {
                best = i;
            }
        }
        return clearances[best] >= threshold * 0.5 ? offsets[best] : 0;
    }

    /**
     * 上升判定（带滞回）：未上升时离目标足够远才触发，上升中接近目标就停止，避免反复升降。
     */
    public static boolean shouldAscend(double playerY, double targetY, double tolerance, boolean ascending) {
        double margin = ascending ? tolerance * 0.2 : tolerance;
        return playerY < targetY - margin;
    }

    /**
     * 下降判定（带滞回），与 {@link #shouldAscend} 对称。
     */
    public static boolean shouldDescend(double playerY, double targetY, double tolerance, boolean descending) {
        double margin = descending ? tolerance * 0.2 : tolerance;
        return playerY > targetY + margin;
    }

    /** 连续检测失败达到 3 次时进入兜底模式。 */
    public static boolean shouldFallback(int failures) {
        return failures >= 3;
    }
}
