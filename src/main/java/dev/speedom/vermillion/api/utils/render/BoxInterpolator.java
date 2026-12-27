package dev.speedom.vermillion.api.utils.render;

import net.minecraft.util.math.Box;

/**
 * 方块描边包围盒平滑插值器（移植自 Lalahack）。
 */
public class BoxInterpolator {
    private final SmoothedFloat minX = new SmoothedFloat();
    private final SmoothedFloat minY = new SmoothedFloat();
    private final SmoothedFloat minZ = new SmoothedFloat();
    private final SmoothedFloat maxX = new SmoothedFloat();
    private final SmoothedFloat maxY = new SmoothedFloat();
    private final SmoothedFloat maxZ = new SmoothedFloat();
    private final SmoothedFloat[] values = new SmoothedFloat[]{this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ};

    public void updateInterpolation(float speed, float deltaTime) {
        for (SmoothedFloat value : this.values) {
            value.update(speed, deltaTime);
        }
    }

    public void setTargetBox(Box box, boolean instant) {
        if (instant) {
            this.minX.setCurrent((float) box.minX);
            this.minY.setCurrent((float) box.minY);
            this.minZ.setCurrent((float) box.minZ);
            this.maxX.setCurrent((float) box.maxX);
            this.maxY.setCurrent((float) box.maxY);
            this.maxZ.setCurrent((float) box.maxZ);
        } else {
            this.minX.setTarget((float) box.minX);
            this.minY.setTarget((float) box.minY);
            this.minZ.setTarget((float) box.minZ);
            this.maxX.setTarget((float) box.maxX);
            this.maxY.setTarget((float) box.maxY);
            this.maxZ.setTarget((float) box.maxZ);
        }
    }

    public Box createBox() {
        return new Box(
                (double) this.minX.getCurrent(),
                (double) this.minY.getCurrent(),
                (double) this.minZ.getCurrent(),
                (double) this.maxX.getCurrent(),
                (double) this.maxY.getCurrent(),
                (double) this.maxZ.getCurrent()
        );
    }

    private static final class SmoothedFloat {
        private float target;
        private float current;

        void setTarget(float value) {
            this.target = value;
        }

        void setCurrent(float value) {
            this.current = value;
        }

        float getCurrent() {
            return this.current;
        }

        void update(float speed, float deltaTime) {
            if (deltaTime <= 0.0F) {
                return;
            }
            float factor = 1.0F - (float) Math.exp(-speed * deltaTime);
            float next = this.current + (this.target - this.current) * factor;
            if (Math.abs(this.target - next) < 1.0E-4F) {
                next = this.target;
            }
            this.current = next;
        }
    }
}
