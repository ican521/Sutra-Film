# 项目改动流程

## 一、改动前先确认

- 先读相关源码，用自己的话复述：改哪个页面/组件、现在什么效果、要改成什么效果、影响范围、验收标准。
- 等主人确认后再动手；理解有歧义先提问，不猜实现。
- 只改本次要求涉及的文件和逻辑，不顺手重构，不调整无关 UI 的布局、尺寸、间距。

## 二、编译与装机验证

- 编译前设置 `JAVA_HOME=C:\Users\15791\.gradle\jdks\jetbrains_s_r_o_-21-amd64-windows.2`。
- 在 `D:\new tvbox` 执行 `.\gradlew.bat :app:assembleDebug --console=plain -q`，必须修到 `BUILD SUCCESSFUL`。
- APK 输出在 `app\build\outputs\apk\debug\app-debug.apk`。
- 用 `adb devices` 确认当前在线的调试设备序列号，再执行 `adb -s <设备序列号> install -r <apk>` 保数据覆盖安装；不自动拉起 App，不用 adb 注入点击/输入，界面验收交给主人。

## 三、记录与提交

- 涉及不可回退的设计决定时，同步更新 `project_memory.md` 的 Hard Constraints。
- 提交前看 `git status`，只 `git add` 本次涉及的文件，不带入无关改动。
- 一次改动一个 commit，提交信息用中文 `类型: 简要描述`，类型限 `feat/fix/ui/refactor/perf/chore/docs/test/revert`，标题不超过 50 字。
- 未经主人明确要求不 push，只做本地 commit。

## 四、仓库清洁

- 禁止入库 APK、`build/`、`.gradle/`、`.kotlin/`、截图录屏、`.work/`、`local.properties`、`*.jks`、`*.keystore` 等可重新生成或敏感文件。
- 清理工作区时保留 `app/build`，避免重编耗时。