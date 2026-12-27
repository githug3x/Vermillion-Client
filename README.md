# Vermillion

**专为 2b2t.xin 打造的 Minecraft 1.21.1 Fabric 公益性质客户端**

[![License](https://img.shields.io/badge/License-MIT-red.svg)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-green.svg)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/Fabric-0.16.10-blue.svg)](https://fabricmc.net/)
[![Free](https://img.shields.io/badge/Price-100%25%20Free-brightgreen.svg)](#公益承诺)

Vermillion 是一个面向 **2b2t.xin** 服务器的开源公益客户端，基于 [Frog](https://github.com/awds14592478/FrogClient) 分支持续维护与深度调校。我们坚持 **完全免费、无付费功能、无后门**，所有模块与更新均向所有玩家开放。

- 官网：<https://vermillion-client.pages.dev>
- 源码仓库：<https://github.com/githug3x/Vermillion-Client>
- 最新版本：<https://github.com/githug3x/Vermillion-Client/releases/tag/1.0FINAL>

---

## 公益承诺

| 承诺 | 说明 |
|---|---|
| **完全免费** | 所有功能永久免费，不设付费墙、不卖 Key、不设会员等级 |
| **无付费功能** | 不存在“付费解锁”“高级版专属”等任何收费设计 |
| **无后门** | 不包含远程控制、暗桩、盗号、木马或任何恶意代码 |
| **开源可审计** | 全部源码公开在 GitHub，任何人可审查、构建与反馈 |
| **无隐私收集** | 不上传账号、聊天记录或客户端配置等个人数据 |

> 如果你遇到任何以 Vermillion 名义收费的渠道，均与项目无关，请勿付款。

---

## 核心功能模块

Vermillion 内置 **200+** 模块，覆盖战斗、移动、玩家、渲染、杂项等分类。以下为针对 2b2t.xin 深度调校的核心功能。

### 1. ElytraFly · 鞘翅飞行

可绕过服务器速度限制的鞘翅飞行模块，针对 2b2t.xin 的移动检测进行了专项优化。

- **使用场景**：长途跑图、跨维度赶路、战斗中快速脱离与重新定位。
- **核心特性**：
  - 支持 `Control` / `Boost` / `Bounce` / `Freeze` / `Rotation` / `Pitch` / `Armored` 等多种飞行模式
  - 可调速度上限与速度渐进（SpeedRamp），平滑运动避免顿挫
  - 烟花自动加速、抗性适配、神龟速度、平滑转向
  - `NoKinetic` 消除鞘翅水平撞墙伤害
  - 自动展开、落地防抖、NCP 旋转控制

### 2. AutoSupplyPlus · 自动秒补

自动补给模块，在战斗中自动补充关键物资，减少回城与手动整理背包的时间。

- **使用场景**：水晶 PVP 持久战、长时间野外作战、潜影盒/末影箱快速补货。
- **核心特性**：
  - 自动放置/打开潜影盒与末影箱，按设定数量智能补货
  - 支持水晶、经验瓶、图腾、金苹果、黑曜石、蜘蛛网、萤石、重生锚、末影珍珠、活塞、红石、床、药水等物资配额
  - `Kit` 模式一键补全整套装备与物资
  - 静默操作（Silent）、自动挖掘、自动开关、范围与延迟可调

### 3. FlatGroundMace · 平地锤+

在平地也能打出重锤高空爆发伤害的落地锤模块。

- **使用场景**：平地近身对抗、反作弊严格环境下的重锤爆发。
- **核心特性**：
  - 模拟高空下坠循环，触发重锤粉碎伤害
  - 9 种模式适配不同反作弊环境
  - 支持假高度、移动同步、攻击延迟等参数调节
  - 平地即可完成重锤爆发，无需天然高低差

### 4. GroundMace · 落地锤

面向地面战斗的重锤辅助模块，自动处理落地瞬间的攻击与状态协同。

- **使用场景**：地面重锤 PVP、落地瞬间补刀、与 NoFall/Criticals 联动。
- **核心特性**：
  - 自动处理 NoFall / Criticals 冲突，避免重锤伤害被吞
  - `OnlyGround` 落地判定、`NoCrystal` 水晶保护
  - 高度、步长、速度与攻击时机可调
  - 支持与 ElytraFly、Surround 等模块协同暂停/恢复

### 5. MaceAura · 重锤光环

自动锁定周围目标并使用重锤进行攻击的光环模块。

- **使用场景**：多人混战、重锤近战自动输出、快速清理周围敌人。
- **核心特性**：
  - 目标范围、攻击范围、触发距离独立可调
  - 假高度（SpoofHeight）、拉回距离、冷却刻数控制
  - 仅重锤、静默切换、背包切换、仅下落/仅空中等条件过滤
  - 支持自动攻击、地面伪装、Timer 加速与目标渲染

### 6. MaceAura+ · 重锤光环+

MaceAura 的增强版本，提供更丰富的攻击模式与更细的目标控制。

- **使用场景**：高强度重锤对抗、复杂地形与多目标切换场景。
- **核心特性**：
  - `Normal` / `Mace` / `Elytra` / `GroundSpoof` / `Xin` 五种攻击模式
  - `Xin` 模式：虚假坠落 + setback 后合法跳跃升空循环，适配 2b2t.xin
  - 目标优先级支持距离 / 角度 / 血量
  - 自动切换（Silent/Inventory）、攻击冷却、纵向位移与伤害覆盖位移
  - 玩家 / 动物 / 怪物 / 村民 / 史莱姆目标过滤

### 7. SpearHunter · 长矛狩猎

自动追踪目标并执行长矛突刺的狩猎模块。

- **使用场景**：远距离锁定目标、长矛追杀、自动保持理想交战距离。
- **核心特性**：
  - 支持按玩家名或目标范围自动追踪
  - 追踪范围、跟随距离、前后距离、最小高度独立可调
  - 渐进加速、转向速度、避障检测与预判（Predict）
  - 击杀模式：自动长矛、长按时间、松开间隔可调

---

## 下载与安装

### 下载

前往 [Releases](https://github.com/githug3x/Vermillion-Client/releases/tag/1.0FINAL) 下载最新构建：

- `vermillion-1.0.jar`

### 环境要求

- Minecraft **1.21.1**
- Fabric Loader **>= 0.15.0**
- Java **21**
- Fabric API（对应 1.21.1）

### 安装步骤

1. 安装 Fabric Loader 与 Fabric API。
2. 将 `vermillion-1.0.jar` 放入 `.minecraft/mods/` 目录。
3. 启动 Minecraft 1.21.1 Fabric 配置。
4. 进入游戏后按 **右 Shift** 打开 ClickGUI。

---

## 使用说明

1. **打开界面**：默认按 `右 Shift` 打开 ClickGUI，可在模块列表中搜索与切换模块。
2. **模块设置**：在模块上右键或展开设置面板，调整滑块、开关、按键绑定等参数。
3. **开启中文**：进入 `ClientSetting → Misc → Chinese` 开启中文显示，模块名与设置项将显示中文。
4. **按键绑定**：每个模块都支持自定义按键，可在模块设置中的 `Key` 项修改。
5. **配置保存**：客户端会自动保存配置，配置文件位于 `.minecraft/vermillion/options.txt`。
6. **按需启用**：建议根据服务器规则与当前场景只开启必要模块，降低被检测风险。

---

## 从源码构建

```bash
git clone https://github.com/githug3x/Vermillion-Client.git
cd Vermillion-Client

# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

构建产物输出至 `build/libs/vermillion-1.0.jar`。

> 项目依赖已随仓库提供于 `lib/` 目录；首次构建需要 Gradle 下载 Fabric Loom 与 Minecraft 映射依赖，请保持网络可用。

---

## 项目结构

```
Vermillion-Client/
├─ src/main/java/dev/speedom/vermillion/   # 客户端核心源码
│  ├─ mod/modules/impl/                    # 功能模块实现
│  ├─ api/                                 # 事件、工具与渲染接口
│  ├─ asm/                                 # Mixin 与 Accessor
│  └─ core/                                # 模块、配置与命令管理
├─ src/main/resources/                     # 资源、语言表、字体与 Mixin 配置
├─ lib/                                    # 构建依赖库
├─ website/                                # 官方网站静态页面
├─ build.gradle                            # 构建配置
└─ gradle.properties                       # 版本与依赖参数
```

---

## 常见问题

**Q：启动游戏时提示缺少依赖？**
请确认已安装 Fabric API，并使用 Java 21 启动 Minecraft 1.21.1。

**Q：模块名称没有显示中文？**
在 ClickGUI 中开启 `ClientSetting → Misc → Chinese`。

**Q：如何反馈 Bug 或建议？**
请在 [Issues](https://github.com/githug3x/Vermillion-Client/issues) 提交，并附上游戏日志与复现步骤。

**Q：客户端是否收费？**
不收费。Vermillion 是公益性质客户端，无任何付费功能与后门。

---

## 版本说明

### 1.0FINAL

首个正式稳定版本，面向 2b2t.xin 服务器发布。

- 完成模块标识与中文汉化整理，统一中文显示名称
- 优化 ElytraFly 鞘翅飞行与反检测逻辑
- 完善 AutoSupplyPlus 自动补给与物资配额
- 集成 FlatGroundMace、GroundMace、MaceAura、MaceAura+、SpearHunter 等核心战斗模块
- 清理历史冗余代码与无效引用，提升构建稳定性
- 完全免费、无付费功能、无后门

---

## 免责声明

本项目仅供学习、研究与技术交流使用。请在遵守服务器规则与当地法律法规的前提下使用；因使用本客户端产生的一切后果由使用者自行承担。

---

## 致谢

- [FrogClient](https://github.com/awds14592478/FrogClient)
- [Fabric](https://fabricmc.net/)
- Minecraft 与 2b2t.xin 社区玩家

## License

[MIT](LICENSE)
