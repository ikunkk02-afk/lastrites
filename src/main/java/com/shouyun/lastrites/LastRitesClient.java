package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.minecraft.client.model.Model;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@Mod(value = LastRites.MODID, dist = Dist.CLIENT)
public final class LastRitesClient {
    public LastRitesClient(IEventBus bus) {
        bus.addListener(SoulFire::register);
        NeoForge.EVENT_BUS.addListener(this::playerPose);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?,?> event) -> {
            var mob=event.getEntity();
            if (mob.deathTime>0 && (mob instanceof net.minecraft.world.entity.player.Player
                    || mob instanceof net.minecraft.world.entity.npc.Villager)
                    && !mob.level().getEntitiesOfClass(Corpse.class,mob.getBoundingBox().inflate(5),
                            body->body.physics!=null && body.ownerId().equals(mob.getUUID())).isEmpty()) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) -> {
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (!LastRites.MODID.equals(id.getNamespace())) return;
            String key="lastrites.tip."+(id.getPath().startsWith("coffin_")?"coffin":id.getPath());
            if (net.minecraft.client.resources.language.I18n.exists(key))
                event.getToolTip().add(net.minecraft.network.chat.Component.translatable(key)
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
        });
        RitualEffects.register();
        CombatVisuals.register();
        RuinMusicClient.register();
        NeoForge.EVENT_BUS.addListener(SealRenderer::draw);
        GravestoneEntity.clientOpener = GravestoneScreen::open;
        PhotoEntity.clientOpener = PhotoScreen::open;
        CostumeSystem.clientCounter = outfit -> {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p == null ? 0 : CostumeSystem.count(p, outfit);
        };
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            if (ModList.get().isLoaded("curios")) CuriosCompatClient.registerRenderers();
            if (ModList.get().isLoaded("accessories")) AccessoriesCompatClient.registerRenderers();
        }));
        bus.addListener(this::extendItems);
        bus.addListener(this::registerRenderers);
        bus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(new CostumeMesh()));
    }

    // Rotate around the hips, keeping the head over the pillow for all four placements.
    private static void recline(PoseStack pose, float facing, float body, float amount, float hip) {
        pose.mulPose(Axis.YP.rotationDegrees(-facing));
        pose.translate(0, hip - (hip + .32) * amount, 0);
        pose.mulPose(Axis.XP.rotationDegrees(-90 * amount));
        pose.translate(0, -hip, 0);
        pose.mulPose(Axis.YP.rotationDegrees(body));
    }

    private static boolean reclining(net.minecraft.world.entity.Entity entity) {
        return entity.getVehicle() instanceof CoffinRest || entity.getVehicle() instanceof Procession;
    }

    public static void animateBody(HumanoidModel<?> model, LivingEntity entity) {
        if (reclining(entity)) {
            model.head.xRot = -.04f;
            model.head.yRot *= .08f;
            model.hat.copyFrom(model.head);
            model.leftArm.xRot = model.rightArm.xRot = model.leftLeg.xRot = model.rightLeg.xRot = 0;
            model.leftArm.zRot = -.045f;
            model.rightArm.zRot = .045f;
        } else if (entity instanceof net.minecraft.world.entity.player.Player player
                && player.isHolding(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id("bier")))
                && !player.level().getEntitiesOfClass(Procession.class, player.getBoundingBox().inflate(6),
                        bier -> bier.carriedBy(player)).isEmpty()) {
            model.leftArm.xRot = model.rightArm.xRot = -1.48f;
            model.leftArm.zRot = -.22f;
            model.rightArm.zRot = .22f;
        }
    }

    public static boolean attackPose(HumanoidModel<?> model, LivingEntity entity, float age) {
        return entity instanceof net.minecraft.world.entity.player.Player player
                && !reclining(entity)
                && RitualEffects.body(model, player, age - player.tickCount);
    }

    public static void turnWrist(PoseStack pose, LivingEntity wearer, net.minecraft.world.entity.HumanoidArm arm) {
        if (wearer instanceof net.minecraft.world.entity.player.Player player && !reclining(wearer))
            RitualEffects.wrist(pose,player,arm,net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }

    public static net.minecraft.world.phys.Vec3 restCamera(net.minecraft.world.entity.Entity entity,
                                                           float partial, net.minecraft.world.phys.Vec3 eye) {
        if (!reclining(entity)) return eye;
        var rest = entity.getVehicle();
        float t = Mth.clamp((rest.tickCount + partial) / 12, 0, 1);
        var pillow = rest.getPosition(partial).add(0, rest instanceof Procession ? .82 : 0, 0).add(net.minecraft.world.phys.Vec3.directionFromRotation(0, rest.getYRot())
                .scale(-.69)).add(0, .04, 0);
        return eye.lerp(pillow, t * t * (3 - 2 * t));
    }

    private void playerPose(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        var rest = player.getVehicle();
        if (!reclining(player)) {
            RitualEffects.shift(event.getPoseStack(),player,event.getPartialTick());
            return;
        }
        float t = Mth.clamp((rest.tickCount + event.getPartialTick()) / 12, 0, 1);
        recline(event.getPoseStack(), rest.getYRot(), Mth.rotLerp(event.getPartialTick(),
                player.yBodyRotO, player.yBodyRot), t * t * (3 - 2 * t), .91f);
    }

    private void extendItems(RegisterClientExtensionsEvent event) {
        for (var entry : LastRites.HANDHELD) {
            if (entry.get() instanceof Offering offering) event.registerItem(new RitualEffects.Hand(), offering);
            if (entry.get() instanceof RitualSword sword) event.registerItem(new SwordRenderer.Extension(sword), sword);
        }
        for (var entry : LastRites.CLOTHING) {
            Garment garment = entry.get();
            event.registerItem(new IClientItemExtensions() {
                @Override
                public Model getGenericArmorModel(LivingEntity wearer, ItemStack item, EquipmentSlot slot, HumanoidModel<?> animated) {
                    return new Model(RenderType::armorCutoutNoCull) {
                        @Override
                        public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
                            CostumeMesh.draw(garment.outfit, slot, animated, pose, out, light, overlay, color);
                        }
                    };
                }
            }, garment);
        }
    }

    private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LastRites.EFFIGY.get(), RitualRenderer::new);
        event.registerEntityRenderer(LastRites.CORPSE.get(),CorpseRenderer::new);
        event.registerEntityRenderer(LastRites.PROCESSION.get(), RitualRenderer::new);
        event.registerEntityRenderer(LastRites.REST.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        net.minecraft.client.renderer.entity.EntityRendererProvider<Jiangshi> renderer = context -> {
            var model = new DefaultedEntityGeoModel<Jiangshi>(LastRites.id("jiangshi"), "head") {
                @Override
                public ResourceLocation getModelResource(Jiangshi mob) {
                    var kind = CorpseKind.of(mob);
                    return kind==null ? super.getModelResource(mob) : LastRites.id("geo/entity/"+kind.id+".geo.json");
                }
                @Override
                public ResourceLocation getTextureResource(Jiangshi mob) {
                    return LastRites.id("textures/figures/jiangshi.png");
                }
            };
            return new GeoEntityRenderer<Jiangshi>(context, model) {
                { shadowRadius = .45f; }

                @Override public void renderRecursively(PoseStack pose, Jiangshi mob, GeoBone bone, RenderType type,
                        net.minecraft.client.renderer.MultiBufferSource buffers, VertexConsumer vertices, boolean rerender,
                        float partial, int light, int overlay, int color) {
                    super.renderRecursively(pose, mob, bone, type, buffers, vertices, rerender, partial, light, overlay, color);
                    if (rerender || !bone.getName().equals("root") || mob.isInvisible() || !mob.isAlive()
                            || CorpseSeal.bound(mob) || mob.rising()) return;
                    var motion = mob.getAnimatableInstanceCache().getManagerForId(getInstanceId(mob))
                            .getAnimationControllers().get("motion");
                    if (motion.getTriggeredAnimation() == Jiangshi.STRIKE)
                        AttackTrails.claws(pose, buffers.getBuffer(AttackTrails.INK), bone);
                }

                @Override public void render(Jiangshi mob, float yaw, float partial, PoseStack pose,
                                             net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
                    pose.pushPose();
                    if (mob.rising()) {
                        float left = mob.remaining() - partial;
                        float t = Mth.clamp((left - 7) / 20, 0, 1);
                        float angle = t * t * (3 - 2 * t);
                        if (left > 32) pose.translate(0, -.19, 0);
                        recline(pose, mob.getYRot(), Mth.rotLerp(partial, mob.yBodyRotO, mob.yBodyRot), angle, 1.04f);
                    }
                    super.render(mob, yaw, partial, pose, buffers, light);
                    pose.popPose();
                }
            };
        };
        event.registerEntityRenderer(LastRites.JIANGSHI.get(),renderer);
        for (var k:CorpseKind.values()) event.registerEntityRenderer(k.type.get(),renderer);
        event.registerBlockEntityRenderer(LastRites.COFFIN.get(), context -> new CoffinRenderer());
        event.registerBlockEntityRenderer(LastRites.GRAVESTONE.get(), GravestoneRenderer::new);
        event.registerBlockEntityRenderer(LastRites.PHOTO.get(), PhotoRenderer::new);
    }
}

