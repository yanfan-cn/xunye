# PLAN-316

## 现状证据
- `ThemeConfigScreen` 有「平板界面」「顶栏与底栏」入口；`EditThemeSheet` 有同名入口。
- `MainScreen` 按 `useRail` 画 `WideNavigationRail`；`useRail` 由旧设置决定，
  手机强制「总是/横屏时」时会画大导轨。
- `BrowserHomeTabScreen.PhoneBrowserHome` 未做方向锁定。

## 方案
1. `AppShellSettings.homeLandscape`（默认 false） + `PreferKey.homeLandscape` + 读写映射 + 设置页开关（仅手机）。
2. `MainScreen`：`effectiveUseRail = useRail && isTabletFormFactor`。
3. `PhoneBrowserHome`：主页展示且开关关闭时锁竖屏，离开/开关打开恢复 `UNSPECIFIED`。
4. 删除两处入口；旧偏好键保留不再读取 UI（不迁移数据）。

## 验证
- 编译 + 构建；真机手机竖/横屏、平板回归。
