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
import java.util.Map;
import java.util.UUID;

/**
 * /signin 与 /qd 命令。
 */
public final class SigninCommand implements CommandExecutor,TabCompleter {
    private final MoBoxGameSignin plugin;
    private final StatusService statusService;

    public SigninCommand(MoBoxGameSignin plugin,StatusService statusService) {
        if (plugin == null || statusService == null) {
            throw new IllegalArgumentException("签到命令依赖不能为空");
        }
        this.plugin = plugin;
        this.statusService = statusService;
    }

    @Override
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player)) {
                plugin.send(sender,"general.player-only",Collections.<String,Object>emptyMap());
                return true;
            }
            if (!sender.hasPermission(SigninPermissions.USE)) {
                plugin.send(sender,"general.no-permission",Collections.<String,Object>emptyMap());
                return true;
            }
            plugin.getMenuService().openSelf((Player) sender);
            return true;
        }
        if (args.length > 1) {
            plugin.send(sender,"command.usage",Collections.<String,Object>emptyMap());
            return true;
        }

        final String targetName = args[0];
        if (sender instanceof Player && targetName.equalsIgnoreCase(sender.getName())) {
            if (!sender.hasPermission(SigninPermissions.USE)) {
                plugin.send(sender,"general.no-permission",Collections.<String,Object>emptyMap());
                return true;
            }
            plugin.getMenuService().openSelf((Player) sender);
            return true;
        }

        if (!sender.hasPermission(SigninPermissions.ADMIN_STATUS)) {
            plugin.send(sender,"general.no-permission",Collections.<String,Object>emptyMap());
            return true;
        }
        final CommandSender viewer = sender;
        TargetResolver.resolve(plugin,targetName,new TargetResolver.Callback() {
            @Override
            public void onFound(UUID playerId,String playerName,boolean online) {
                if (viewer instanceof Player) {
                    Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                    placeholders.put("player",playerName);
                    plugin.send(viewer,"command.viewing-other",placeholders);
                    plugin.getMenuService().openTarget((Player) viewer,playerId,playerName,true);
                } else {
                    statusService.sendTargetStatus(viewer,playerId,playerName);
                }
            }

            @Override
            public void onNotFound(String input) {
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("player",input);
                plugin.send(viewer,"general.player-not-found",placeholders);
            }

            @Override
            public void onError(Throwable throwable) {
                if (AsyncUtil.isRejected(throwable)) {
                    plugin.send(viewer,"general.database-busy",Collections.<String,Object>emptyMap());
                } else {
                    plugin.getRuntimeBridge().error("解析签到目标玩家失败",AsyncUtil.unwrap(throwable));
                    plugin.send(viewer,"general.database-error",Collections.<String,Object>emptyMap());
                }
            }
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        List<String> result = new ArrayList<String>();
        if (args.length > 1 || !sender.hasPermission(SigninPermissions.ADMIN_STATUS)) {
            return result;
        }
        String prefix = args.length == 0 ? "" : args[0];
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase().startsWith(prefix.toLowerCase())) {
                result.add(player.getName());
            }
        }
        Collections.sort(result);
        return result;
    }
}