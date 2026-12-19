package org.moboxmc.MoBoxGame.Signin.Menu;

import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Signin.Config.SigninPermissions;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninData;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.Integration.SigninMenuBridge;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Service.DatabaseExecutor;
import org.moboxmc.MoBoxGame.Signin.Service.SigninProgress;
import org.moboxmc.MoBoxGame.Signin.Util.AsyncUtil;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Signin 业务菜单协调器。
 *
 * MenuApi 负责 Holder、Listener、会话、点击保护和跨版本材质；本类只负责异步读取
 * 签到业务视图并把上下文交给已注册的 MenuProvider。
 */
public final class SigninMenuService {
    public static final String MENU_ID = "moboxgame-signin";
    public static final String STATE_VIEW = "signin-view";
    public static final String STATE_TARGET_ID = "signin-target-id";
    public static final String STATE_TARGET_NAME = "signin-target-name";
    public static final String STATE_VIEW_ONLY = "signin-view-only";
    public static final String STATE_TOKEN = "signin-token";

    private final MoBoxGameSignin plugin;
    private final SigninRepository repository;
    private final DatabaseExecutor executor;
    private final SigninMenuBridge menuBridge;
    private final Map<UUID,OpenState> openStates = new ConcurrentHashMap<UUID,OpenState>();
    private final Map<UUID,UUID> requestTokens = new ConcurrentHashMap<UUID,UUID>();

    public SigninMenuService(MoBoxGameSignin plugin,SigninRepository repository,DatabaseExecutor executor,
                             SigninMenuBridge menuBridge) {
        if (plugin == null || repository == null || executor == null || menuBridge == null) {
            throw new IllegalArgumentException("签到菜单服务依赖不能为空");
        }
        this.plugin = plugin;
        this.repository = repository;
        this.executor = executor;
        this.menuBridge = menuBridge;
    }

    public void openSelf(Player viewer) {
        if (viewer == null) {
            return;
        }
        if (!prepareOpen(viewer,false)) {
            return;
        }
        openAsync(viewer,viewer.getUniqueId(),viewer.getName(),false);
    }

    public void openTarget(Player viewer,UUID targetId,String targetName,boolean viewOnly) {
        if (viewer == null || targetId == null) {
            return;
        }
        if (!prepareOpen(viewer,viewOnly)) {
            return;
        }
        openAsync(viewer,targetId,targetName == null ? "" : targetName,viewOnly);
    }

    public void refreshOpenMenu(final Player viewer) {
        if (viewer == null || !viewer.isOnline()) {
            return;
        }
        final UUID viewerId = viewer.getUniqueId();
        final OpenState state = openStates.get(viewerId);
        if (state == null) {
            return;
        }
        if (!menuBridge.isAvailable()) {
            plugin.send(viewer,"menu.unavailable",Collections.<String,Object>emptyMap());
            return;
        }
        if (!menuBridge.isOpen(viewer)) {
            openStates.remove(viewerId,state);
            return;
        }

        final UUID requestId = UUID.randomUUID();
        requestTokens.put(viewerId,requestId);
        final SigninSettings settings = plugin.getSigninSettings();
        CompletableFuture<SigninView> future = executor.submit(new Callable<SigninView>() {
            @Override
            public SigninView call() throws Exception {
                SigninData data = repository.loadPlayerData(state.targetId,state.targetName);
                return SigninProgress.evaluate(data,Instant.now(),settings);
            }
        });
        future.whenComplete(new BiConsumer<SigninView,Throwable>() {
            @Override
            public void accept(final SigninView view,final Throwable throwable) {
                boolean scheduled = plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        if (!requestId.equals(requestTokens.get(viewerId))) {
                            return;
                        }
                        if (throwable != null || !viewer.isOnline()) {
                            requestTokens.remove(viewerId,requestId);
                            if (throwable != null) {
                                handleLoadError(viewer,"刷新签到菜单失败",throwable,true);
                            }
                            return;
                        }
                        OpenState current = openStates.get(viewerId);
                        if (current != state || !menuBridge.isOpen(viewer)) {
                            requestTokens.remove(viewerId,requestId);
                            return;
                        }
                        openWithView(viewer,state.targetId,state.targetName,state.viewOnly,
                                view,requestId,true);
                    }
                });
                if (!scheduled) {
                    requestTokens.remove(viewerId,requestId);
                    if (throwable != null) {
                        plugin.getRuntimeBridge().error("签到菜单刷新回调无法调度到主线程：player="
                                + viewer.getName(),AsyncUtil.unwrap(throwable));
                    }
                }
            }
        });
    }

    private void openAsync(final Player viewer,final UUID targetId,final String targetName,
                           final boolean viewOnly) {
        final UUID viewerId = viewer.getUniqueId();
        final UUID requestId = UUID.randomUUID();
        requestTokens.put(viewerId,requestId);
        final SigninSettings settings = plugin.getSigninSettings();
        CompletableFuture<SigninView> future = executor.submit(new Callable<SigninView>() {
            @Override
            public SigninView call() throws Exception {
                SigninData data = repository.loadPlayerData(targetId,targetName);
                return SigninProgress.evaluate(data,Instant.now(),settings);
            }
        });
        future.whenComplete(new BiConsumer<SigninView,Throwable>() {
            @Override
            public void accept(final SigninView view,final Throwable throwable) {
                boolean scheduled = plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        if (!requestId.equals(requestTokens.get(viewerId))) {
                            return;
                        }
                        if (throwable != null) {
                            requestTokens.remove(viewerId,requestId);
                            handleLoadError(viewer,"加载签到菜单失败",throwable,false);
                            return;
                        }
                        if (!viewer.isOnline()) {
                            requestTokens.remove(viewerId,requestId);
                            return;
                        }
                        openWithView(viewer,targetId,targetName,viewOnly,view,requestId,false);
                    }
                });
                if (!scheduled) {
                    requestTokens.remove(viewerId,requestId);
                    if (throwable != null) {
                        plugin.getRuntimeBridge().error("签到菜单打开回调无法调度到主线程：player="
                                + viewer.getName(),AsyncUtil.unwrap(throwable));
                    }
                }
            }
        });
    }

    private void openWithView(Player viewer,UUID targetId,String targetName,boolean viewOnly,
                              SigninView view,UUID requestId,boolean refresh) {
        if (!requestId.equals(requestTokens.get(viewer.getUniqueId()))) {
            return;
        }
        String token = UUID.randomUUID().toString();
        Map<String,Object> state = new LinkedHashMap<String,Object>();
        state.put(STATE_VIEW,view);
        state.put(STATE_TARGET_ID,targetId == null ? "" : targetId.toString());
        state.put(STATE_TARGET_NAME,targetName);
        state.put(STATE_VIEW_ONLY,Boolean.valueOf(viewOnly));
        state.put(STATE_TOKEN,token);
        state.put("target",targetName);
        state.put("viewer",viewer.getName());
        putCommonPlaceholders(state,view);

        boolean opened = menuBridge.open(viewer,state);
        if (!opened) {
            requestTokens.remove(viewer.getUniqueId(),requestId);
            if (!menuBridge.isAvailable()) {
                plugin.send(viewer,"menu.unavailable",Collections.<String,Object>emptyMap());
            } else {
                plugin.send(viewer,refresh ? "menu.refresh-failed" : "menu.open-failed",
                        Collections.<String,Object>emptyMap());
            }
            plugin.getRuntimeBridge().warn("MenuApi 未能打开签到菜单：viewer=" + viewer.getName()
                    + " target=" + targetName + " viewOnly=" + viewOnly + " refresh=" + refresh);
            return;
        }
        openStates.put(viewer.getUniqueId(),new OpenState(token,targetId,targetName,viewOnly));
        requestTokens.remove(viewer.getUniqueId(),requestId);
        if (refresh) {
            plugin.getRuntimeBridge().info("签到菜单已刷新：viewer=" + viewer.getName()
                    + " target=" + targetName);
        }
    }

    private boolean prepareOpen(Player viewer,boolean viewOnly) {
        if (!viewer.isOnline()) {
            return false;
        }
        if (!menuBridge.isAvailable()) {
            plugin.send(viewer,"menu.unavailable",Collections.<String,Object>emptyMap());
            plugin.getRuntimeBridge().warn("签到 GUI 不可用：" + menuBridge.getUnavailableReason());
            return false;
        }
        if (!viewer.hasPermission(SigninPermissions.MENU_USE)
                && !viewer.hasPermission(SigninPermissions.MENU_ADMIN)) {
            plugin.send(viewer,"menu.permission",Collections.<String,Object>emptyMap());
            return false;
        }
        if (viewOnly) {
            if (!viewer.hasPermission(SigninPermissions.ADMIN_STATUS)) {
                plugin.send(viewer,"general.no-permission",Collections.<String,Object>emptyMap());
                return false;
            }
        } else if (!viewer.hasPermission(SigninPermissions.USE)) {
            plugin.send(viewer,"general.no-permission",Collections.<String,Object>emptyMap());
            return false;
        }
        return true;
    }

    private void handleLoadError(Player viewer,String logMessage,Throwable throwable,boolean refresh) {
        if (AsyncUtil.isRejected(throwable)) {
            plugin.send(viewer,"general.database-busy",Collections.<String,Object>emptyMap());
            return;
        }
        plugin.getRuntimeBridge().error(logMessage + "：player=" + viewer.getName(),
                AsyncUtil.unwrap(throwable));
        plugin.send(viewer,refresh ? "menu.refresh-failed" : "general.database-error",
                Collections.<String,Object>emptyMap());
    }

    public void handleProviderClose(UUID viewerId,String token) {
        if (viewerId == null || token == null) {
            return;
        }
        OpenState current = openStates.get(viewerId);
        if (current != null && token.equals(current.token)) {
            openStates.remove(viewerId,current);
        }
    }

    public boolean reloadMenuRegistration() {
        openStates.clear();
        requestTokens.clear();
        boolean reloaded = menuBridge.reloadProvider();
        if (!reloaded) {
            plugin.getRuntimeBridge().warn("签到 MenuProvider 重新注册失败，GUI 暂时不可用");
        } else {
            plugin.getRuntimeBridge().info("签到 MenuProvider 已重新注册");
        }
        return reloaded;
    }

    public void shutdown() {
        openStates.clear();
        requestTokens.clear();
        menuBridge.unregister();
    }

    public boolean isMenuAvailable() {
        return menuBridge.isAvailable();
    }

    public String getUnavailableReason() {
        return menuBridge.getUnavailableReason();
    }

    private static void putCommonPlaceholders(Map<String,Object> state,SigninView view) {
        state.put("streak",String.valueOf(view.getStatus().getStreakDays()));
        state.put("total",String.valueOf(view.getStatus().getTotalDays()));
        state.put("next_streak",String.valueOf(view.getNextStreakDays()));
        state.put("cycle",String.valueOf(view.getCurrentCycle()));
        state.put("cycle_day",String.valueOf(view.getCompletedCycleDays()));
        state.put("pending_claims",String.valueOf(view.getPendingClaims()));
        state.put("failed_claims",String.valueOf(view.getFailedClaims()));
        state.put("next_reset",view.getNextResetText());
    }

    private static final class OpenState {
        private final String token;
        private final UUID targetId;
        private final String targetName;
        private final boolean viewOnly;

        private OpenState(String token,UUID targetId,String targetName,boolean viewOnly) {
            this.token = token;
            this.targetId = targetId;
            this.targetName = targetName;
            this.viewOnly = viewOnly;
        }
    }
}