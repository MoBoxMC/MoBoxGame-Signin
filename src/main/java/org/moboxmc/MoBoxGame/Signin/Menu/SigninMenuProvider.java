package org.moboxmc.MoBoxGame.Signin.Menu;

import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Menu.API.IconSpec;
import org.moboxmc.MoBoxGame.Menu.API.MenuAction;
import org.moboxmc.MoBoxGame.Menu.API.MenuActionHandler;
import org.moboxmc.MoBoxGame.Menu.API.MenuCanvas;
import org.moboxmc.MoBoxGame.Menu.API.MenuClick;
import org.moboxmc.MoBoxGame.Menu.API.MenuContext;
import org.moboxmc.MoBoxGame.Menu.API.MenuProvider;
import org.moboxmc.MoBoxGame.Signin.Config.GuiSettings;
import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Signin.Config.SigninPermissions;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Util.RewardSummaryUtil;

import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Signin 动态 MenuProvider。
 *
 * Provider 只根据 MenuContext 中的业务视图渲染，不访问数据库；签到查询和事务仍在
 * SigninMenuService 与 ClaimService 中完成。
 */
public final class SigninMenuProvider implements MenuProvider {
    private static final DateTimeFormatter RESET_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final MoBoxGameSignin plugin;

    public SigninMenuProvider(MoBoxGameSignin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        this.plugin = plugin;
    }

    @Override
    public String getMenuId() {
        return SigninMenuService.MENU_ID;
    }

    @Override
    public int getSize() {
        return plugin.getSigninSettings().getGui().getSize();
    }

    @Override
    public String getTitle(MenuContext context) {
        String title = plugin.getSigninSettings().getGui().getTitle();
        String target = context.getString(SigninMenuService.STATE_TARGET_NAME,context.getPlayer().getName());
        return title.replace("{player}",target);
    }

    @Override
    public void render(MenuContext context,MenuCanvas canvas) {
        SigninSettings settings = plugin.getSigninSettings();
        MessageBundle messages = plugin.getMessageBundle();
        GuiSettings gui = settings.getGui();
        SigninView view = context.getArgument(SigninMenuService.STATE_VIEW,SigninView.class,null);
        if (view == null) {
            renderInvalid(context,canvas,gui,messages);
            return;
        }
        String targetName = context.getString(SigninMenuService.STATE_TARGET_NAME,context.getPlayer().getName());
        boolean viewOnly = Boolean.TRUE.equals(context.getArgument(SigninMenuService.STATE_VIEW_ONLY,
                Boolean.class,Boolean.FALSE));
        String viewerName = context.getPlayer().getName();
        Map<String,Object> base = placeholders(view,targetName,viewerName,settings,messages);

        if (gui.isFillerEnabled()) {
            canvas.fill(icon(gui.getFillerMaterialName(),gui.getFillerData(),gui.getFillerName(),
                    Collections.<String>emptyList()));
        }
        placeBase(canvas,gui,view,settings,messages,base);
        placeStatus(canvas,gui,base,messages);
        placeStreak(canvas,gui,base,messages);
        placeTotal(canvas,gui,base,messages);
        placeCycle(canvas,gui,view,settings,messages,base);
        placeMilestones(canvas,gui,view,settings,messages,base);
        placeClaimButton(canvas,gui,view,messages,base,viewOnly);
        if (gui.getBackSlot() >= 0) {
            canvas.button(gui.getBackSlot(),icon("ARROW",0,
                    messages.get("gui.back-button.name",base),
                    messages.getList("gui.back-button.lore",base)),MenuAction.back());
        }
    }

    private void renderInvalid(MenuContext context,MenuCanvas canvas,GuiSettings gui,MessageBundle messages) {
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        placeholders.put("player",context.getPlayer().getName());
        canvas.fill(icon("BARRIER",0,messages.get("menu.invalid-session",placeholders),
                Collections.<String>emptyList()));
        if (gui.getBackSlot() >= 0) {
            canvas.button(gui.getBackSlot(),icon("ARROW",0,
                    messages.get("gui.back-button.name",placeholders),
                    messages.getList("gui.back-button.lore",placeholders)),MenuAction.back());
        }
    }

    private void placeBase(MenuCanvas canvas,GuiSettings gui,SigninView view,SigninSettings settings,
                           MessageBundle messages,Map<String,Object> base) {
        RewardDefinition reward = settings.getRewards().getEnabledBaseReward();
        if (reward == null) {
            Map<String,Object> placeholders = copy(base);
            placeholders.put("reward_summary",RewardSummaryUtil.summarize(null,messages));
            canvas.set(gui.getBaseSlot(),icon("STAINED_GLASS_PANE",7,
                    messages.get("gui.base.empty-name",placeholders),
                    messages.getList("gui.base.locked-lore",placeholders)));
            return;
        }
        Map<String,Object> placeholders = copy(base);
        placeholders.put("reward_name",reward.getDisplayName());
        placeholders.put("reward_summary",RewardSummaryUtil.summarize(reward,messages));
        String loreKey = view.getStatus().isSignedToday() ? "gui.base.claimed-lore" : "gui.base.claimable-lore";
        canvas.set(gui.getBaseSlot(),icon(reward.getIconMaterialName(),reward.getIconData(),
                messages.get("gui.base.item-name",placeholders),messages.getList(loreKey,placeholders)));
    }

    private void placeStatus(MenuCanvas canvas,GuiSettings gui,
                             Map<String,Object> placeholders,MessageBundle messages) {
        canvas.set(gui.getStatusSlot(),icon("PAPER",0,
                messages.get("gui.status.item-name",placeholders),
                messages.getList("gui.status.lore",placeholders)));
    }

    private void placeStreak(MenuCanvas canvas,GuiSettings gui,Map<String,Object> placeholders,
                             MessageBundle messages) {
        canvas.set(gui.getStreakSlot(),icon("ARROW",0,
                messages.get("gui.streak.item-name",placeholders),
                messages.getList("gui.streak.lore",placeholders)));
    }

    private void placeTotal(MenuCanvas canvas,GuiSettings gui,Map<String,Object> placeholders,
                            MessageBundle messages) {
        canvas.set(gui.getTotalSlot(),icon("BOOK",0,
                messages.get("gui.total.item-name",placeholders),
                messages.getList("gui.total.lore",placeholders)));
    }

    private void placeCycle(MenuCanvas canvas,GuiSettings gui,SigninView view,SigninSettings settings,
                            MessageBundle messages,Map<String,Object> base) {
        int cycleLength = settings.getRewards().getCycleLength();
        for (int day = 1; day <= cycleLength; day++) {
            Map<String,Object> placeholders = copy(base);
            placeholders.put("day",String.valueOf(day));
            int slot = gui.getCycleSlots().get(day - 1).intValue();
            RewardDefinition reward = settings.getRewards().getEnabledCycleReward(day);
            if (reward == null) {
                placeholders.put("reward_summary",RewardSummaryUtil.summarize(null,messages));
                canvas.set(slot,icon("STAINED_GLASS_PANE",7,
                        messages.get("gui.cycle.empty-name",placeholders),
                        messages.getList("gui.cycle.empty-lore",placeholders)));
                continue;
            }
            placeholders.put("reward_name",reward.getDisplayName());
            placeholders.put("reward_summary",RewardSummaryUtil.summarize(reward,messages));
            boolean claimed = day <= view.getCompletedCycleDays()
                    || view.getClaimedCycleDays().contains(Integer.valueOf(day));
            boolean claimable = !view.getStatus().isSignedToday()
                    && day == view.getCompletedCycleDays() + 1;
            String loreKey = claimed ? "gui.cycle.claimed-lore"
                    : (claimable ? "gui.cycle.claimable-lore" : "gui.cycle.locked-lore");
            canvas.set(slot,icon(reward.getIconMaterialName(),reward.getIconData(),
                    messages.get("gui.cycle.item-name",placeholders),
                    messages.getList(loreKey,placeholders)));
        }
    }

    private void placeMilestones(MenuCanvas canvas,GuiSettings gui,SigninView view,SigninSettings settings,
                                 MessageBundle messages,Map<String,Object> base) {
        List<Integer> milestoneDays = settings.getRewards().getEnabledMilestoneDays();
        for (int i = 0; i < milestoneDays.size(); i++) {
            int day = milestoneDays.get(i).intValue();
            RewardDefinition reward = settings.getRewards().getEnabledMilestoneReward(day);
            if (reward == null) {
                continue;
            }
            int slot = gui.getMilestoneSlots().get(i).intValue();
            Map<String,Object> placeholders = copy(base);
            placeholders.put("day",String.valueOf(day));
            placeholders.put("threshold",String.valueOf(day));
            placeholders.put("reward_name",reward.getDisplayName());
            placeholders.put("reward_summary",RewardSummaryUtil.summarize(reward,messages));
            String loreKey;
            if (view.getClaimedMilestoneDays().contains(Integer.valueOf(day))) {
                loreKey = "gui.milestone.claimed-lore";
            } else if (view.isCanClaimToday() && day <= view.getNextStreakDays()) {
                loreKey = "gui.milestone.claimable-lore";
            } else if (view.getStatus().isSignedToday() && day <= view.getStatus().getStreakDays()) {
                loreKey = "gui.milestone.pending-next-lore";
            } else {
                loreKey = "gui.milestone.locked-lore";
            }
            canvas.set(slot,icon(reward.getIconMaterialName(),reward.getIconData(),
                    messages.get("gui.milestone.item-name",placeholders),
                    messages.getList(loreKey,placeholders)));
        }
    }

    private void placeClaimButton(MenuCanvas canvas,GuiSettings gui,SigninView view,
                                  MessageBundle messages,Map<String,Object> base,boolean viewOnly) {
        String nameKey;
        String loreKey;
        int data;
        if (viewOnly) {
            nameKey = "gui.claim-button.view-only-name";
            loreKey = "gui.claim-button.view-only-lore";
            data = 4;
        } else if (!view.isCanClaimToday()) {
            nameKey = "gui.claim-button.claimed-name";
            loreKey = "gui.claim-button.claimed-lore";
            data = 7;
        } else {
            nameKey = "gui.claim-button.claimable-name";
            loreKey = "gui.claim-button.claimable-lore";
            data = 5;
        }
        IconSpec.Builder builder = IconSpec.builder("STAINED_GLASS_PANE").data(data)
                .name(messages.get(nameKey,base)).lore(messages.getList(loreKey,base));
        if (!viewOnly && view.isCanClaimToday()) {
            builder.glowing(true);
        }
        canvas.button(gui.getClaimSlot(),builder.build(),MenuAction.custom(new MenuActionHandler() {
            @Override
            public void handle(MenuContext context,MenuClick click) {
                //点击由 onClick 统一处理，这里只让 MenuApi 识别为可点击按钮。
            }
        }));
    }

    @Override
    public void onClick(MenuContext context,MenuClick click) {
        SigninView view = context.getArgument(SigninMenuService.STATE_VIEW,SigninView.class,null);
        SigninSettings settings = plugin.getSigninSettings();
        if (view == null) {
            plugin.send(context.getPlayer(),"menu.invalid-session",Collections.<String,Object>emptyMap());
            return;
        }
        if (click.getTopSlot() != settings.getGui().getClaimSlot() || click.isNumberKey()) {
            return;
        }
        if (!context.isCurrent()) {
            plugin.send(context.getPlayer(),"menu.expired",Collections.<String,Object>emptyMap());
            return;
        }
        boolean viewOnly = Boolean.TRUE.equals(context.getArgument(SigninMenuService.STATE_VIEW_ONLY,
                Boolean.class,Boolean.FALSE));
        if (viewOnly) {
            plugin.send(context.getPlayer(),"player.view-only",Collections.<String,Object>emptyMap());
            return;
        }
        Player player = context.getPlayer();
        if (!player.hasPermission(SigninPermissions.USE)) {
            plugin.send(player,"general.no-permission",Collections.<String,Object>emptyMap());
            return;
        }
        plugin.getClaimService().claim(player);
    }

    @Override
    public void onClose(MenuContext context) {
        String token = context.getString(SigninMenuService.STATE_TOKEN,"");
        plugin.getMenuService().handleProviderClose(context.getPlayer().getUniqueId(),token);
    }

    private static Map<String,Object> placeholders(SigninView view,String targetName,String viewerName,
                                                   SigninSettings settings,MessageBundle messages) {
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        placeholders.put("player",targetName);
        placeholders.put("target",targetName);
        placeholders.put("viewer",viewerName);
        placeholders.put("streak",String.valueOf(view.getStatus().getStreakDays()));
        placeholders.put("total",String.valueOf(view.getStatus().getTotalDays()));
        placeholders.put("next_streak",String.valueOf(view.getNextStreakDays()));
        placeholders.put("cycle",String.valueOf(view.getCurrentCycle()));
        placeholders.put("cycle_day",String.valueOf(view.getCompletedCycleDays()));
        placeholders.put("today_status",messages.get(view.getStatus().isSignedToday()
                ? "gui.status.today-signed" : "gui.status.today-unsigned",
                Collections.<String,Object>emptyMap()));
        placeholders.put("time_zone",settings.getTimeZone().getId());
        placeholders.put("reset_time",settings.getResetTime().format(RESET_TIME_FORMAT));
        placeholders.put("next_reset",view.getNextResetText());
        placeholders.put("pending_claims",String.valueOf(view.getPendingClaims()));
        placeholders.put("failed_claims",String.valueOf(view.getFailedClaims()));
        return placeholders;
    }

    private static Map<String,Object> copy(Map<String,Object> source) {
        return new LinkedHashMap<String,Object>(source);
    }

    private static IconSpec icon(String material,int data,String name,List<String> lore) {
        return IconSpec.builder(material).data(data).name(name).lore(lore).build();
    }
}