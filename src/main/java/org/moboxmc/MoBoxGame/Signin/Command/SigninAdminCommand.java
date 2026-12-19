package org.moboxmc.MoBoxGame.Signin.Command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Signin.Config.SigninPermissions;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Service.StatusService;
import org.moboxmc.MoBoxGame.Signin.Service.TargetResolver;
import org.moboxmc.MoBoxGame.Signin.Util.AsyncUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * /signinadmin 管理命令。
 */
public final class SigninAdminCommand implements CommandExecutor,TabCompleter {
    private final MoBoxGameSignin plugin;
    private final StatusService statusService;

    public SigninAdminCommand(MoBoxGameSignin plugin,StatusService statusService) {
        if (plugin == null || statusService == null) {
            throw new IllegalArgumentException("签到管理命令依赖不能为空");
        }
        this.plugin = plugin;
        this.statusService = statusService;
    }

    @Override
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (args.length == 0) {
            sendAdminUsage(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if ("reload".equals(sub)) {
            if (!require(sender,SigninPermissions.ADMIN_RELOAD)) {
                return true;
            }
            if (args.length != 1) {
                sendAdminUsage(sender);
                return true;
            }
            if (plugin.reloadPluginConfig()) {
                plugin.send(sender,"general.reload-success",Collections.<String,Object>emptyMap());
                plugin.send(sender,"general.reload-note",Collections.<String,Object>emptyMap());
                if (!plugin.isMenuAvailable()) {
                    plugin.send(sender,"menu.unavailable",Collections.<String,Object>emptyMap());
                }
            } else {
                plugin.send(sender,"general.reload-failed",Collections.<String,Object>emptyMap());
            }
            return true;
        }
        if ("reset".equals(sub)) {
            if (!require(sender,SigninPermissions.ADMIN_RESET)) {
                return true;
            }
            if (args.length != 2) {
                sendAdminUsage(sender);
                return true;
            }
            resetPlayer(sender,args[1]);
            return true;
        }
        if ("status".equals(sub)) {
            if (!require(sender,SigninPermissions.ADMIN_STATUS)) {
                return true;
            }
            if (args.length == 1) {
                statusService.sendDatabaseStatus(sender);
                return true;
            }
            if (args.length == 2) {
                sendStatus(sender,args[1]);
                return true;
            }
            sendAdminUsage(sender);
            return true;
        }
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        placeholders.put("value",args[0]);
        plugin.send(sender,"general.unknown-subcommand",placeholders);
        sendAdminUsage(sender);
        return true;
    }

    private void sendStatus(final CommandSender sender,String name) {
        TargetResolver.resolve(plugin,name,new TargetResolver.Callback() {
            @Override
            public void onFound(UUID playerId,String playerName,boolean online) {
                statusService.sendTargetStatus(sender,playerId,playerName);
            }

            @Override
            public void onNotFound(String input) {
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("player",input);
                plugin.send(sender,"general.player-not-found",placeholders);
            }

            @Override
            public void onError(Throwable throwable) {
                handleResolveError(sender,throwable);
            }
        });
    }

    private void resetPlayer(final CommandSender sender,String name) {
        TargetResolver.resolve(plugin,name,new TargetResolver.Callback() {
            @Override
            public void onFound(final UUID playerId,final String playerName,boolean online) {
                CompletableFuture<Boolean> future = plugin.getDatabaseExecutor().submit(
                        new Callable<Boolean>() {
                            @Override
                            public Boolean call() throws Exception {
                                return Boolean.valueOf(plugin.getRepository().resetPlayer(playerId));
                            }
                        });
                future.whenComplete(new BiConsumer<Boolean,Throwable>() {
                    @Override
                    public void accept(final Boolean reset,final Throwable throwable) {
                        plugin.runSync(new Runnable() {
                            @Override
                            public void run() {
                                if (throwable != null) {
                                    handleDatabaseError(sender,"重置玩家签到数据失败：" + playerName,throwable);
                                    return;
                                }
                                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                                placeholders.put("player",playerName);
                                plugin.send(sender,Boolean.TRUE.equals(reset)
                                        ? "admin.reset-success" : "admin.reset-empty",placeholders);
                                Player target = Bukkit.getPlayer(playerId);
                                if (target != null) {
                                    plugin.refreshOpenMenu(target);
                                }
                                if (sender instanceof Player) {
                                    plugin.refreshOpenMenu((Player) sender);
                                }
                            }
                        });
                    }
                });
            }

            @Override
            public void onNotFound(String input) {
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("player",input);
                plugin.send(sender,"general.player-not-found",placeholders);
            }

            @Override
            public void onError(Throwable throwable) {
                handleResolveError(sender,throwable);
            }
        });
    }

    private void handleResolveError(CommandSender sender,Throwable throwable) {
        if (AsyncUtil.isRejected(throwable)) {
            plugin.send(sender,"general.database-busy",Collections.<String,Object>emptyMap());
        } else {
            plugin.getRuntimeBridge().error("解析签到管理目标玩家失败",AsyncUtil.unwrap(throwable));
            plugin.send(sender,"general.database-error",Collections.<String,Object>emptyMap());
        }
    }

    private void handleDatabaseError(CommandSender sender,String logMessage,Throwable throwable) {
        if (AsyncUtil.isRejected(throwable)) {
            plugin.send(sender,"general.database-busy",Collections.<String,Object>emptyMap());
        } else {
            plugin.getRuntimeBridge().error(logMessage,AsyncUtil.unwrap(throwable));
            plugin.send(sender,"general.database-error",Collections.<String,Object>emptyMap());
        }
    }

    private boolean require(CommandSender sender,String permission) {
        if (!sender.hasPermission(permission)) {
            plugin.send(sender,"general.no-permission",Collections.<String,Object>emptyMap());
            return false;
        }
        return true;
    }

    private void sendAdminUsage(CommandSender sender) {
        plugin.sendList(sender,"command.admin-usage",Collections.<String,Object>emptyMap());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        List<String> result = new ArrayList<String>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            addIfAllowed(result,prefix,"reload",sender,SigninPermissions.ADMIN_RELOAD);
            addIfAllowed(result,prefix,"reset",sender,SigninPermissions.ADMIN_RESET);
            addIfAllowed(result,prefix,"status",sender,SigninPermissions.ADMIN_STATUS);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String permission = null;
            if ("reset".equals(sub)) {
                permission = SigninPermissions.ADMIN_RESET;
            } else if ("status".equals(sub)) {
                permission = SigninPermissions.ADMIN_STATUS;
            }
            if (permission != null && sender.hasPermission(permission)) {
                String prefix = args[1].toLowerCase(Locale.ROOT);
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getName().toLowerCase().startsWith(prefix)) {
                        result.add(player.getName());
                    }
                }
            }
        }
        Collections.sort(result);
        return result;
    }

    private static void addIfAllowed(List<String> result,String prefix,String candidate,
                                     CommandSender sender,String permission) {
        if (sender.hasPermission(permission) && candidate.startsWith(prefix)) {
            result.add(candidate);
        }
    }
}