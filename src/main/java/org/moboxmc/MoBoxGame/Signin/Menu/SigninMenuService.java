package org.moboxmc.MoBoxGame.Signin.Menu;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.moboxmc.MoBoxGame.Signin.Config.GuiSettings;
import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninData;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Service.DatabaseExecutor;
import org.moboxmc.MoBoxGame.Signin.Service.SigninProgress;
import org.moboxmc.MoBoxGame.Signin.Util.RewardSummaryUtil;
import org.moboxmc.MoBoxGame.Signin.Util.TextUtil;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BiConsumer;

/**
 * 构建、打开并刷新玩家签到 GUI。
 */
public final class SigninMenuService {
    private static final DateTimeFormatter RESET_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final MoBoxGameSignin plugin;
    private final SigninRepository repository;
    private final DatabaseExecutor executor;

    public SigninMenuService(MoBoxGameSignin plugin,SigninRepository repository,DatabaseExecutor executor) {
        if (plugin == null || repository == null || executor == null) {
            throw new IllegalArgumentException("签到菜单服务依赖不能为空");
        }
        this.plugin = plugin;
        this.repository = repository;
        this.executor = executor;
    }

    public void openSelf(Player viewer) {
        if (viewer == null) {
            return;
        }
        loadAndOpen(viewer,viewer.getUniqueId(),viewer.getName(),false);
    }

    public void openTarget(Player viewer,UUID targetId,String targetName,boolean viewOnly) {
        if (viewer == null || targetId == null) {
            return;
        }
        loadAndOpen(viewer,targetId,targetName == null ? "" : targetName,viewOnly);
    }

    public void refreshOpenMenu(Player viewer) {
        if (viewer == null) {
            return;
        }
        Object holder = viewer.getOpenInventory().getTopInventory().getHolder();
        if (!(holder instanceof SigninMenuHolder)) {
            return;
        }
        SigninMenuHolder menuHolder = (SigninMenuHolder) holder;
        openTarget(viewer,menuHolder.getTargetId(),menuHolder.getTargetName(),menuHolder.isViewOnly());
    }

    private void loadAndOpen(final Player viewer,final UUID targetId,final String targetName,
                             final boolean viewOnly) {
        final SigninSettings settings = plugin.getSigninSettings();
        final MessageBundle messages = plugin.getMessageBundle();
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
                        if (throwable != null) {
                            Throwable cause = unwrap(throwable);
                            if (cause instanceof RejectedExecutionException) {
                                plugin.send(viewer,"general.database-busy",Collections.<String,Object>emptyMap());
                            } else {
                                plugin.getRuntimeBridge().error("加载签到菜单失败：player=" + viewer.getName(),cause);
                                plugin.send(viewer,"general.database-error",Collections.<String,Object>emptyMap());
                            }
                            return;
                        }
                        if (!viewer.isOnline()) {
                            return;
                        }
                        open(viewer,view,targetName,viewOnly,settings,messages);
                    }
                });
                if (!scheduled && throwable != null) {
                    plugin.getRuntimeBridge().error("签到菜单回调无法调度到主线程：player=" + viewer.getName(),
                            unwrap(throwable));
                }
            }
        });
    }

    private void open(Player viewer,SigninView view,String targetName,boolean viewOnly,
                      SigninSettings settings,MessageBundle messages) {
        GuiSettings gui = settings.getGui();
        Map<String,Object> titlePlaceholders = new LinkedHashMap<String,Object>();
        titlePlaceholders.put("player",targetName);
        titlePlaceholders.put("target",targetName);
        titlePlaceholders.put("viewer",viewer.getName());
        String title = messages.formatRaw(gui.getTitle(),titlePlaceholders);
        SigninMenuHolder holder = new SigninMenuHolder(viewer.getUniqueId(),view.getStatus().getPlayerId(),
                targetName,viewOnly,gui.getClaimSlot());
        Inventory inventory = Bukkit.createInventory(holder,gui.getSize(),title);
        holder.setInventory(inventory);

        if (gui.isFillerEnabled()) {
            ItemStack filler = createIcon(gui.getFillerMaterial(),gui.getFillerName(),
                    Collections.<String>emptyList());
            for (int i = 0; i < gui.getSize(); i++) {
                inventory.setItem(i,filler.clone());
            }
        }

        placeBaseReward(inventory,gui,view,settings,messages);
        placeStatus(inventory,gui,view,viewer,targetName,settings,messages);
        placeStreak(inventory,gui,view,viewer,targetName,messages);
        placeTotal(inventory,gui,view,viewer,targetName,messages);
        placeCycleRewards(inventory,gui,view,viewer,targetName,settings,messages);
        placeMilestones(inventory,gui,view,viewer,targetName,settings,messages);
        placeClaimButton(inventory,gui,view,viewer,targetName,viewOnly,messages);
        viewer.openInventory(inventory);
    }

    private void placeBaseReward(Inventory inventory,GuiSettings gui,SigninView view,
                                 SigninSettings settings,MessageBundle messages) {
        RewardDefinition reward = settings.getRewards().getEnabledBaseReward();
        Map<String,Object> placeholders = commonPlaceholders(view,"");
        if (reward == null) {
            placeholders.put("reward_summary",RewardSummaryUtil.summarize(null,messages));
            inventory.setItem(gui.getBaseSlot(),createIcon(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                    messages.get("gui.base.empty-name",placeholders),
                    messages.getList("gui.base.locked-lore",placeholders)));
            return;
        }
        placeholders.put("reward_name",TextUtil.color(reward.getDisplayName()));
        placeholders.put("reward_summary",RewardSummaryUtil.summarize(reward,messages));
        String loreKey = view.getStatus().isSignedToday() ? "gui.base.claimed-lore" : "gui.base.claimable-lore";
        inventory.setItem(gui.getBaseSlot(),createIcon(reward.getIcon(),
                messages.get("gui.base.item-name",placeholders),
                messages.getList(loreKey,placeholders)));
    }

    private void placeStatus(Inventory inventory,GuiSettings gui,SigninView view,Player viewer,
                             String targetName,SigninSettings settings,MessageBundle messages) {
        Map<String,Object> placeholders = commonPlaceholders(view,targetName);
        placeholders.put("viewer",viewer.getName());
        placeholders.put("today_status",messages.get(view.getStatus().isSignedToday()
                ? "gui.status.today-signed" : "gui.status.today-unsigned",
                Collections.<String,Object>emptyMap()));
        placeholders.put("time_zone",settings.getTimeZone().getId());
        placeholders.put("reset_time",settings.getResetTime().format(RESET_TIME_FORMAT));
        placeholders.put("next_reset",view.getNextResetText());
        inventory.setItem(gui.getStatusSlot(),createIcon(Material.PLAYER_HEAD,
                messages.get("gui.status.item-name",placeholders),
                messages.getList("gui.status.lore",placeholders)));
    }

    private void placeStreak(Inventory inventory,GuiSettings gui,SigninView view,Player viewer,
                             String targetName,MessageBundle messages) {
        Map<String,Object> placeholders = commonPlaceholders(view,targetName);
        placeholders.put("viewer",viewer.getName());
        inventory.setItem(gui.getStreakSlot(),createIcon(Material.CLOCK,
                messages.get("gui.streak.item-name",placeholders),
                messages.getList("gui.streak.lore",placeholders)));
    }

    private void placeTotal(Inventory inventory,GuiSettings gui,SigninView view,Player viewer,
                            String targetName,MessageBundle messages) {
        Map<String,Object> placeholders = commonPlaceholders(view,targetName);
        placeholders.put("viewer",viewer.getName());
        inventory.setItem(gui.getTotalSlot(),createIcon(Material.BOOK,
                messages.get("gui.total.item-name",placeholders),
                messages.getList("gui.total.lore",placeholders)));
    }

    private void placeCycleRewards(Inventory inventory,GuiSettings gui,SigninView view,Player viewer,
                                   String targetName,SigninSettings settings,MessageBundle messages) {
        int cycleLength = settings.getRewards().getCycleLength();
        for (int day = 1; day <= cycleLength; day++) {
            Map<String,Object> placeholders = commonPlaceholders(view,targetName);
            placeholders.put("viewer",viewer.getName());
            placeholders.put("day",String.valueOf(day));
            int slot = gui.getCycleSlots().get(day - 1).intValue();
            RewardDefinition reward = settings.getRewards().getEnabledCycleReward(day);
            if (reward == null) {
                placeholders.put("reward_summary",RewardSummaryUtil.summarize(null,messages));
                inventory.setItem(slot,createIcon(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        messages.get("gui.cycle.empty-name",placeholders),
                        messages.getList("gui.cycle.empty-lore",placeholders)));
                continue;
            }
            placeholders.put("reward_name",TextUtil.color(reward.getDisplayName()));
            placeholders.put("reward_summary",RewardSummaryUtil.summarize(reward,messages));
            boolean claimed = day <= view.getCompletedCycleDays()
                    || view.getClaimedCycleDays().contains(Integer.valueOf(day));
            boolean claimable = !view.getStatus().isSignedToday()
                    && day == view.getCompletedCycleDays() + 1;
            String loreKey;
            if (claimed) {
                loreKey = "gui.cycle.claimed-lore";
            } else if (claimable) {
                loreKey = "gui.cycle.claimable-lore";
            } else {
                loreKey = "gui.cycle.locked-lore";
            }
            inventory.setItem(slot,createIcon(reward.getIcon(),
                    messages.get("gui.cycle.item-name",placeholders),
                    messages.getList(loreKey,placeholders)));
        }
    }

    private void placeMilestones(Inventory inventory,GuiSettings gui,SigninView view,Player viewer,
                                 String targetName,SigninSettings settings,MessageBundle messages) {
        List<Integer> milestoneDays = settings.getRewards().getEnabledMilestoneDays();
        for (int i = 0; i < milestoneDays.size(); i++) {
            int milestoneDay = milestoneDays.get(i).intValue();
            RewardDefinition reward = settings.getRewards().getEnabledMilestoneReward(milestoneDay);
            if (reward == null) {
                continue;
            }
            int slot = gui.getMilestoneSlots().get(i).intValue();
            Map<String,Object> placeholders = commonPlaceholders(view,targetName);
            placeholders.put("viewer",viewer.getName());
            placeholders.put("day",String.valueOf(milestoneDay));
            placeholders.put("threshold",String.valueOf(milestoneDay));
            placeholders.put("reward_name",TextUtil.color(reward.getDisplayName()));
            placeholders.put("reward_summary",RewardSummaryUtil.summarize(reward,messages));
            String loreKey;
            if (view.getClaimedMilestoneDays().contains(Integer.valueOf(milestoneDay))) {
                loreKey = "gui.milestone.claimed-lore";
            } else if (view.isCanClaimToday() && milestoneDay <= view.getNextStreakDays()) {
                loreKey = "gui.milestone.claimable-lore";
            } else if (view.getStatus().isSignedToday()
                    && milestoneDay <= view.getStatus().getStreakDays()) {
                loreKey = "gui.milestone.pending-next-lore";
            } else {
                loreKey = "gui.milestone.locked-lore";
            }
            inventory.setItem(slot,createIcon(reward.getIcon(),
                    messages.get("gui.milestone.item-name",placeholders),
                    messages.getList(loreKey,placeholders)));
        }
    }

    private void placeClaimButton(Inventory inventory,GuiSettings gui,SigninView view,Player viewer,
                                  String targetName,boolean viewOnly,MessageBundle messages) {
        Map<String,Object> placeholders = commonPlaceholders(view,targetName);
        placeholders.put("viewer",viewer.getName());
        Material material;
        String nameKey;
        String loreKey;
        if (viewOnly) {
            material = Material.YELLOW_CONCRETE;
            nameKey = "gui.claim-button.view-only-name";
            loreKey = "gui.claim-button.view-only-lore";
        } else if (!view.isCanClaimToday()) {
            material = Material.GRAY_CONCRETE;
            nameKey = "gui.claim-button.claimed-name";
            loreKey = "gui.claim-button.claimed-lore";
        } else {
            material = Material.LIME_CONCRETE;
            nameKey = "gui.claim-button.claimable-name";
            loreKey = "gui.claim-button.claimable-lore";
        }
        inventory.setItem(gui.getClaimSlot(),createIcon(material,
                messages.get(nameKey,placeholders),
                messages.getList(loreKey,placeholders)));
    }

    private static Map<String,Object> commonPlaceholders(SigninView view,String playerName) {
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        placeholders.put("player",playerName);
        placeholders.put("target",playerName);
        placeholders.put("streak",String.valueOf(view.getStatus().getStreakDays()));
        placeholders.put("total",String.valueOf(view.getStatus().getTotalDays()));
        placeholders.put("next_streak",String.valueOf(view.getNextStreakDays()));
        placeholders.put("cycle",String.valueOf(view.getCurrentCycle()));
        placeholders.put("cycle_day",String.valueOf(view.getCompletedCycleDays()));
        return placeholders;
    }

    private static ItemStack createIcon(Material material,String name,List<String> lore) {
        Material iconMaterial = material == null ? Material.CHEST : material;
        ItemStack item = new ItemStack(iconMaterial);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null && !name.isEmpty()) {
                meta.setDisplayName(TextUtil.color(name));
            }
            if (lore != null && !lore.isEmpty()) {
                List<String> colored = new ArrayList<String>(lore.size());
                for (int i = 0; i < lore.size(); i++) {
                    colored.add(TextUtil.color(lore.get(i)));
                }
                meta.setLore(colored);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable cause = throwable;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
