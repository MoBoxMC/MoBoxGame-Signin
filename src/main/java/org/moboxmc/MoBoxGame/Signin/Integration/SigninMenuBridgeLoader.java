package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.plugin.Plugin;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;

/**
 * 只在 MoBoxGame-Menu 已启用时反射加载真实 MenuApi 桥接。
 */
public final class SigninMenuBridgeLoader {
    private static final String MENU_PLUGIN_NAME = "MoBoxGame-Menu";
    private static final String BRIDGE_CLASS = "org.moboxmc.MoBoxGame.Signin.Integration.MenuApiSigninBridge";

    private SigninMenuBridgeLoader() {
    }

    public static SigninMenuBridge load(MoBoxGameSignin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        RuntimeBridge logger = plugin.getRuntimeBridge();
        Plugin menuPlugin = plugin.getServer().getPluginManager().getPlugin(MENU_PLUGIN_NAME);
        if (menuPlugin == null || !menuPlugin.isEnabled()) {
            String reason = "MoBoxGame-Menu 未安装或未启用，签到 GUI 已禁用";
            if (logger != null) {
                logger.warn(reason);
            }
            return new UnavailableSigninMenuBridge(reason);
        }
        try {
            Class<?> bridgeClass = Class.forName(BRIDGE_CLASS,true,plugin.getClass().getClassLoader());
            Object instance = bridgeClass.getConstructor(MoBoxGameSignin.class).newInstance(plugin);
            if (!(instance instanceof SigninMenuBridge)) {
                throw new IllegalStateException("MenuApi 桥接未实现 SigninMenuBridge");
            }
            SigninMenuBridge bridge = (SigninMenuBridge) instance;
            if (!bridge.isAvailable()) {
                String reason = "MenuApi 服务不可用，签到 GUI 已禁用";
                if (logger != null) {
                    logger.warn(reason + "：" + bridge.getUnavailableReason());
                }
                return new UnavailableSigninMenuBridge(reason + "：" + bridge.getUnavailableReason());
            }
            if (logger != null) {
                logger.info("MoBoxGame-Signin 已注册 MenuProvider，GUI 使用 MoBoxGame-Menu 统一会话");
            }
            return bridge;
        } catch (Throwable throwable) {
            String reason = "MoBoxGame-Menu API 不兼容，签到 GUI 已禁用";
            if (logger != null) {
                logger.error(reason + "，请检查 MoBoxGame-Menu 版本",throwable);
            }
            return new UnavailableSigninMenuBridge(reason + "：" + throwable.getClass().getSimpleName());
        }
    }
}