package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.moboxmc.MoBoxGame.Menu.API.IconSpec;
import org.moboxmc.MoBoxGame.Menu.API.MenuAction;
import org.moboxmc.MoBoxGame.Menu.API.MenuActionHandler;
import org.moboxmc.MoBoxGame.Menu.API.MenuApi;
import org.moboxmc.MoBoxGame.Menu.API.MenuApiProvider;
import org.moboxmc.MoBoxGame.Menu.API.MenuCanvas;
import org.moboxmc.MoBoxGame.Menu.API.MenuClick;
import org.moboxmc.MoBoxGame.Menu.API.MenuContext;
import org.moboxmc.MoBoxGame.Menu.API.MenuProvider;
import org.moboxmc.MoBoxGame.Signin.Menu.SigninMenuProvider;
import org.moboxmc.MoBoxGame.Signin.Menu.SigninMenuService;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;

import java.util.Collections;
import java.util.Map;

/**
 * 真实 MenuApi 接入实现；仅由 SigninMenuBridgeLoader 反射加载。
 */
public final class MenuApiSigninBridge implements SigninMenuBridge {
    private final MoBoxGameSignin signin;
    private final Plugin owner;
    private MenuApi api;
    private SigninMenuProvider provider;
    private boolean registered;

    public MenuApiSigninBridge(MoBoxGameSignin signin) throws Exception {
        if (signin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        this.signin = signin;
        this.owner = signin;
        validateApiShape();
        this.api = MenuApiProvider.get();
        if (api == null) {
            throw new IllegalStateException("ServicesManager 中没有 MenuApi");
        }
        this.provider = new SigninMenuProvider(signin);
        this.registered = api.register(owner,provider);
        if (!registered) {
            throw new IllegalStateException("菜单 ID 注册失败：" + SigninMenuService.MENU_ID);
        }
    }

    private static void validateApiShape() throws NoSuchMethodException {
        MenuApi.class.getMethod("register",Plugin.class,MenuProvider.class);
        MenuApi.class.getMethod("unregisterAll",Plugin.class);
        MenuApi.class.getMethod("open",Player.class,String.class,Map.class);
        MenuApi.class.getMethod("refresh",Player.class);
        MenuApi.class.getMethod("isOpen",Player.class,String.class);
        MenuProvider.class.getMethod("getPermission");
        MenuProvider.class.getMethod("onClose",MenuContext.class);
        MenuCanvas.class.getMethod("button",int.class,IconSpec.class,MenuAction.class);
        MenuCanvas.class.getMethod("fill",IconSpec.class);
        MenuContext.class.getMethod("getState");
        MenuContext.class.getMethod("getArgument",String.class,Class.class,Object.class);
        MenuContext.class.getMethod("isCurrent");
        MenuClick.class.getMethod("getTopSlot");
        MenuAction.class.getMethod("back");
        MenuAction.class.getMethod("custom",MenuActionHandler.class);
        IconSpec.Builder.class.getMethod("data",int.class);
        IconSpec.Builder.class.getMethod("name",String.class);
        IconSpec.Builder.class.getMethod("lore",java.util.List.class);
        IconSpec.Builder.class.getMethod("build");
    }

    private boolean ensureRegistered() {
        try {
            MenuApi current = MenuApiProvider.get();
            if (current == null) {
                api = null;
                registered = false;
                return false;
            }
            if (current != api) {
                api = current;
                registered = false;
            }
            if (provider == null) {
                provider = new SigninMenuProvider(signin);
            }
            if (!registered || !api.isRegistered(SigninMenuService.MENU_ID)) {
                registered = api.register(owner,provider);
            }
            return registered;
        } catch (Throwable throwable) {
            registered = false;
            signin.getRuntimeBridge().error("检查 MenuApi/Provider 注册失败",throwable);
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        return ensureRegistered();
    }

    @Override
    public String getUnavailableReason() {
        return registered ? "" : "MenuApi 服务或 Signin MenuProvider 未注册";
    }

    @Override
    public boolean open(Player viewer,Map<String,Object> state) {
        if (!ensureRegistered()) {
            return false;
        }
        try {
            return api.open(viewer,SigninMenuService.MENU_ID,
                    state == null ? Collections.<String,Object>emptyMap() : state);
        } catch (Throwable throwable) {
            signin.getRuntimeBridge().error("MenuApi 打开签到菜单失败：player="
                    + (viewer == null ? "null" : viewer.getName()),throwable);
            return false;
        }
    }

    @Override
    public boolean isOpen(Player viewer) {
        if (!ensureRegistered() || viewer == null) {
            return false;
        }
        try {
            return api.isOpen(viewer,SigninMenuService.MENU_ID);
        } catch (Throwable throwable) {
            signin.getRuntimeBridge().error("MenuApi 查询签到菜单会话失败",throwable);
            return false;
        }
    }

    @Override
    public boolean reloadProvider() {
        try {
            if (api != null) {
                api.unregisterAll(owner);
            }
            registered = false;
            provider = new SigninMenuProvider(signin);
            return ensureRegistered();
        } catch (Throwable throwable) {
            registered = false;
            signin.getRuntimeBridge().error("重新注册 Signin MenuProvider 失败",throwable);
            return false;
        }
    }

    @Override
    public void unregister() {
        try {
            if (api != null) {
                api.unregisterAll(owner);
            }
        } catch (Throwable throwable) {
            signin.getRuntimeBridge().error("注销 Signin MenuProvider 失败",throwable);
        } finally {
            registered = false;
        }
    }
}