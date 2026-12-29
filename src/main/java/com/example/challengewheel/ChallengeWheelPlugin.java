package com.example.challengewheel;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.*;

import java.time.Duration;
import java.util.*;

public class ChallengeWheelPlugin extends JavaPlugin implements Listener {

    private final Map<UUID, Integer> balances = new HashMap<>();
    private final Set<UUID> frozenPlayers = new HashSet<>();
    private final Map<UUID, String> activeChallenge = new HashMap<>();
    private final List<String> challengePool = new ArrayList<>();
    private final Random random = new Random();

    private Location hubCenter;
    private Location wheelBlockLoc;
    private UUID shopVillagerId;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadChallenges();
        Bukkit.getPluginManager().registerEvents(this, this);

        // تحدي عشوائي كل دقيقتين (2400 ticks) - غيّرها إلى 1200 لدقيقة واحدة
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    spinWheelFor(p);
                }
            }
        }.runTaskTimer(this, 2400L, 2400L);

        // إظهار الرصيد أسفل الشاشة عبر ActionBar
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    int bal = balances.getOrDefault(p.getUniqueId(), 0);
                    p.sendActionBar(Component.text("$ Money: " + bal, NamedTextColor.GOLD));
                }
            }
        }.runTaskTimer(this, 20L, 20L);
    }

    private void loadChallenges() {
        List<String> list = getConfig().getStringList("challenges");
        challengePool.clear();
        challengePool.addAll(list);
        Collections.shuffle(challengePool, random);
    }

    private String nextRandomChallenge() {
        if (challengePool.isEmpty()) loadChallenges();
        return challengePool.remove(0);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;

        if (cmd.getName().equalsIgnoreCase("wheelsetup")) {
            buildHub(player.getLocation());
            player.sendMessage(Component.text("تم بناء النافورة والمحل والعجلة بنجاح!", NamedTextColor.GREEN));
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("wheeltest")) {
            spinWheelFor(player);
            return true;
        }
        return false;
    }

    private void buildHub(Location origin) {
        World world = origin.getWorld();
        if (world == null) return;
        hubCenter = origin.clone().add(0, 0, 6);

        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                world.getBlockAt(hubCenter.clone().add(x, -1, z)).setType(Material.SMOOTH_STONE);
            }
        }

        // الوسط: نافورة
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                boolean border = Math.abs(x) == 2 || Math.abs(z) == 2;
                world.getBlockAt(hubCenter.clone().add(x, 0, z))
                        .setType(border ? Material.QUARTZ_BLOCK : Material.WATER);
            }
        }
        world.getBlockAt(hubCenter.clone().add(0, 2, 0)).setType(Material.SEA_LANTERN);

        // يمين النافورة: محل القروي
        Location shopLoc = hubCenter.clone().add(6, 0, 0);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                world.getBlockAt(shopLoc.clone().add(x, 0, z)).setType(Material.OAK_PLANKS);
                if (Math.abs(x) == 2 || Math.abs(z) == 2) {
                    world.getBlockAt(shopLoc.clone().add(x, 1, z)).setType(Material.OAK_FENCE);
                }
            }
        }
        Villager villager = world.spawn(shopLoc.clone().add(0, 1, 0), Villager.class, v -> {
            v.customName(Component.text("تاجر التنين", NamedTextColor.GOLD));
            v.setCustomNameVisible(true);
            v.setAI(false);
            v.setInvulnerable(true);
        });
        shopVillagerId = villager.getUniqueId();

        // يسار النافورة: منطقة العجلة
        Location wheelArea = hubCenter.clone().add(-6, 0, 0);
        wheelBlockLoc = wheelArea.clone().add(0, 1, 0);
        world.getBlockAt(wheelArea.clone().add(0, 0, 0)).setType(Material.GOLD_BLOCK);
        world.getBlockAt(wheelBlockLoc).setType(Material.LODESTONE);
    }

    private void spinWheelFor(Player player) {
        frozenPlayers.add(player.getUniqueId());
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);

        new BukkitRunnable() {
            int ticks = 0;
            String picked = nextRandomChallenge();

            @Override
            public void run() {
                if (!player.isOnline()) {
                    frozenPlayers.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                if (ticks < 30) {
                    String preview = challengePool.isEmpty() ? picked : challengePool.get(ticks % challengePool.size());
                    player.showTitle(Title.title(
                        Component.text("🎡 تدور العجلة...", NamedTextColor.YELLOW),
                        Component.text(preview, NamedTextColor.AQUA),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(250), Duration.ZERO)
                    ));
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.0f + (ticks * 0.02f));
                    ticks += 3;
                } else {
                    activeChallenge.put(player.getUniqueId(), picked);
                    player.showTitle(Title.title(
                        Component.text("التحدي:", NamedTextColor.GOLD),
                        Component.text(picked, NamedTextColor.WHITE),
                        Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))
                    ));
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                    frozenPlayers.remove(player.getUniqueId());
                    cancel();
                }
            }
        }.runTaskTimer(this, 0L, 3L);
    }

    public void completeChallenge(Player player, boolean success) {
        activeChallenge.remove(player.getUniqueId());
        int current = balances.getOrDefault(player.getUniqueId(), 0);
        if (success) {
            balances.put(player.getUniqueId(), current + 5);
            player.sendMessage(Component.text("✔ نجحت! +5 Money", NamedTextColor.GREEN));
        } else {
            balances.put(player.getUniqueId(), Math.max(0, current - 5));
            player.sendMessage(Component.text("✘ فشلت! -5 Money", NamedTextColor.RED));
            triggerRandomEvent(player);
        }
        updateScoreboard(player);
    }

    private void triggerRandomEvent(Player player) {
        World w = player.getWorld();
        switch (random.nextInt(3)) {
            case 0 -> w.setStorm(true);
            case 1 -> w.setTime(w.getTime() < 12000 ? 14000L : 1000L);
            case 2 -> {
                Block b = player.getLocation().add(0, 2, 0).getBlock();
                if (b.getType().isAir()) b.setType(Material.WATER);
            }
        }
    }

    private void openDragonShop(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("متجر التنين"));
        inv.setItem(11, shopItem(Material.ENDER_PEARL, "لؤلؤة إندر", 10));
        inv.setItem(13, shopItem(Material.ENDER_EYE, "عين إندر", 25));
        inv.setItem(15, shopItem(Material.OBSIDIAN, "أوبسيديان x4", 15));
        player.openInventory(inv);
    }

    private ItemStack shopItem(Material mat, String name, int price) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name + " - $" + price, NamedTextColor.YELLOW));
        meta.lore(List.of(Component.text("السعر: " + price + " Money", NamedTextColor.GRAY)));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInteractWheel(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null || wheelBlockLoc == null) return;
        if (e.getClickedBlock().getLocation().equals(wheelBlockLoc) && e.getAction().isRightClick()) {
            e.setCancelled(true);
            spinWheelFor(e.getPlayer());
        }
    }

    @EventHandler
    public void onInteractVillager(PlayerInteractEntityEvent e) {
        if (shopVillagerId != null && e.getRightClicked().getUniqueId().equals(shopVillagerId)) {
            e.setCancelled(true);
            openDragonShop(e.getPlayer());
        }
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!e.getView().title().equals(Component.text("متجر التنين"))) return;
        e.setCancelled(true);
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int price = switch (clicked.getType()) {
            case ENDER_PEARL -> 10;
            case ENDER_EYE -> 25;
            case OBSIDIAN -> 15;
            default -> 999;
        };

        int bal = balances.getOrDefault(p.getUniqueId(), 0);
        if (bal < price) {
            p.sendMessage(Component.text("رصيدك غير كافٍ!", NamedTextColor.RED));
            return;
        }
        balances.put(p.getUniqueId(), bal - price);
        p.getInventory().addItem(new ItemStack(clicked.getType(), clicked.getType() == Material.OBSIDIAN ? 4 : 1));
        updateScoreboard(p);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (frozenPlayers.contains(e.getPlayer().getUniqueId())) {
            if (!e.getFrom().toVector().equals(e.getTo().toVector())) {
                e.setTo(e.getFrom());
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        balances.putIfAbsent(e.getPlayer().getUniqueId(), 0);
        updateScoreboard(e.getPlayer());
    }

    private void updateScoreboard(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = board.registerNewObjective("money", Criteria.DUMMY, Component.text("HUD", NamedTextColor.GOLD));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        int bal = balances.getOrDefault(player.getUniqueId(), 0);
        obj.getScore("$ Money: " + bal).setScore(1);
        player.setScoreboard(board);
    }
}
