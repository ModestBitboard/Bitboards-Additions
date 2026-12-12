package ca.bitboard.bitboard;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.*;

@Mod(BitboardMod.MODID)
public class BitboardMod {
    public static final String MODID = "bitboard";

    // My player UUID
    private static final UUID BITBOARD_UUID = UUID.fromString("ce4871bf-16ce-46be-83ab-27ff9633a733");

    // Helper to identify me
    private boolean isBitboard(Player player) {
        return player.getUUID().equals(BITBOARD_UUID)
                || player.getGameProfile().getName().equalsIgnoreCase("Bitboard");
    }

    // Registries
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);
    public static final DeferredRegister<PaintingVariant> PAINTINGS = DeferredRegister.create(Registries.PAINTING_VARIANT, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // A custom painting of my favourite brass duck
    public static final RegistryObject<PaintingVariant> PROTOTYPE = PAINTINGS.register("prototype",
            () -> new PaintingVariant(32, 32));

    // My theme as a music disc
    public static final RegistryObject<SoundEvent> PROTOTYPE_SOUND = registerSound("music_disc.prototype");

    public static final RegistryObject<Item> DISC_PROTOTYPE = ITEMS.register("music_disc_prototype",
            () -> new RecordItem(8, PROTOTYPE_SOUND, new Item.Properties().stacksTo(1).rarity(Rarity.RARE), 3400));

    // Tracks delayed hat equip after login/respawn so modpack scripts don't overwrite it
    private static final Map<UUID, Integer> PENDING_HAT_EQUIPS = new HashMap<>();

    // My special hat item class
    public static class BitboardsHatItem extends Item implements Equipable {
        public BitboardsHatItem(Properties properties) {
            super(properties);
        }

        @Override
        public EquipmentSlot getEquipmentSlot() {
            return EquipmentSlot.HEAD;
        }

        // Make a leathery noise on equip
        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_LEATHER;
        }

        // Swap whatever is currently in head slot with hat on right-click
        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return this.swapWithEquipmentSlot(this, level, player, hand);
        }

        // Endermen like me :)
        @Override
        public boolean isEnderMask(ItemStack stack, Player player, EnderMan endermanEntity) {
            return true;
        }

        // Lore and ability tooltip meant to be seemless with Create
        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.bitboard.bitboards_hat.tooltip")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    // Register my hat as an in-game wearable item
    public static final RegistryObject<Item> BITBOARDS_HAT = ITEMS.register("bitboards_hat",
            () -> new BitboardsHatItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    // Add a custom Creative Mode Tab for my additions
    public static final RegistryObject<CreativeModeTab> BITBOARD_TAB = CREATIVE_MODE_TABS.register("bitboard_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.bitboard"))
                    .icon(() -> BITBOARDS_HAT.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(BITBOARDS_HAT.get());
                        //output.accept(DISC_PROTOTYPE.get()); -- Doesn't have audio yet.
                    }).build());

    private static RegistryObject<SoundEvent> registerSound(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, name)));
    }

    public BitboardMod(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        ITEMS.register(modEventBus);
        SOUND_EVENTS.register(modEventBus);
        PAINTINGS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);

        // Listen to in-game player events
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void scheduleHatCheck(Player player) {
        if (player.level().isClientSide) return;

        if (isBitboard(player)) {
            // Wait 10 ticks (0.5 seconds) to wait for the inventory to load
            PENDING_HAT_EQUIPS.put(player.getUUID(), 10);
        }
    }

    // Triggers when joining a world/server
    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        scheduleHatCheck(event.getEntity());
    }

    // Triggers whenever player respawns after dying
    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        scheduleHatCheck(event.getEntity());
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING_HAT_EQUIPS.isEmpty()) return;

        Iterator<Map.Entry<UUID, Integer>> iterator = PENDING_HAT_EQUIPS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Integer> entry = iterator.next();
            int ticksLeft = entry.getValue() - 1;

            if (ticksLeft <= 0) {
                ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player != null && player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
                    player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(BITBOARDS_HAT.get()));
                }
                iterator.remove();
            } else {
                entry.setValue(ticksLeft);
            }
        }
    }

    // Drop my hat if I'm killed by another player. Otherwise, don't.
    @SubscribeEvent
    public void onPlayerDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player victim && isBitboard(victim)) {

            boolean killedByAnotherPlayer = event.getSource().getEntity() instanceof Player killer
                    && !killer.getUUID().equals(victim.getUUID());

            if (!killedByAnotherPlayer) {
                event.getDrops().removeIf(itemEntity -> itemEntity.getItem().is(BITBOARDS_HAT.get()));
            }
        }
    }
}
