package dev.speedom.vermillion;

/**
 * 兼容桩：给 KitCommand 用的 KIT_CONFIG 类型。
 * 允许 migrated 模块调用 setCurrentKit 而不报编译错误。
 */
public class KitConfigCompat {
    private String currentKit = "";
    
    public void setCurrentKit(String name) {
        this.currentKit = name;
    }
    
    public String getCurrentKit() {
        return currentKit;
    }
}
