package com.shouyun.lastrites;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.WorldDataConfiguration;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.UUID;

@EventBusSubscriber(modid = LastRites.MODID, value = Dist.CLIENT)
public final class Showroom {
    private static final String WORLD = "LastRites-" + UUID.randomUUID().toString().substring(0, 8);
    private static boolean opened;
    private static volatile boolean built;
    private static final String BLADES = System.getProperty("lastrites.bladeCheck", "");
    private static final boolean MOTION = BLADES.startsWith("motion");
    private static final boolean STAGE = BLADES.startsWith("ritualcombat_stage");
    private static final BlockPos COFFIN = new BlockPos(1, -60, 4);
    private static Jiangshi actor;
    private static boolean previousGui;
    private static int frames;
    private static final int Y = -60;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!opened && mc.screen instanceof TitleScreen && mc.getOverlay() == null && mc.isGameLoadFinished()) {
            opened = true;
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(8256L, true, false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL)
                            .value().createWorldDimensions(), mc.screen);
        }
        if (BLADES.equals("sites") && mc.player != null && mc.level != null) {
            frames++;
            var api = vazkii.patchouli.api.PatchouliAPI.get();
            var id=LastRites.id("guide");
            if (frames==50) api.openBookGUI(id);
            if (frames==85) api.openBookEntry(id,LastRites.id("blessing"),0);
            if (frames==120) api.openBookEntry(id,LastRites.id("upgrade"),2);
            if (frames==155) api.openBookEntry(id,LastRites.id("set_official"),0);
            if (frames==75||frames==110||frames==145||frames==180)
                Screenshot.grab(mc.gameDirectory,"sites-"+frames+".png",mc.getMainRenderTarget(),msg->{});
            if(frames==186) api.openBookEntry(id, LastRites.id("blades"),0);
            if(frames==190) api.openBookEntry(id, LastRites.id("blades"),2);
            if(frames==194) api.openBookEntry(id, LastRites.id("blades"),4);
            if(frames==198) api.openBookEntry(id, LastRites.id("blades"),6);
            if(frames==202) api.openBookEntry(id, LastRites.id("blessing"),0);
            if(frames==206) api.openBookEntry(id, LastRites.id("burn"),0);
            if(frames==210) api.openBookEntry(id, LastRites.id("burn"),2);
            if(frames==214) api.openBookEntry(id, LastRites.id("clothes"),0);
            if(frames==218) api.openBookEntry(id, LastRites.id("coffin"),0);
            if(frames==222) api.openBookEntry(id, LastRites.id("coffin"),2);
            if(frames==226) api.openBookEntry(id, LastRites.id("coffins"),0);
            if(frames==230) api.openBookEntry(id, LastRites.id("coffins"),2);
            if(frames==234) api.openBookEntry(id, LastRites.id("coffins"),4);
            if(frames==238) api.openBookEntry(id, LastRites.id("copy"),0);
            if(frames==242) api.openBookEntry(id, LastRites.id("escort"),0);
            if(frames==246) api.openBookEntry(id, LastRites.id("escort"),2);
            if(frames==250) api.openBookEntry(id, LastRites.id("first"),0);
            if(frames==254) api.openBookEntry(id, LastRites.id("furnish"),0);
            if(frames==258) api.openBookEntry(id, LastRites.id("furnish"),2);
            if(frames==262) api.openBookEntry(id, LastRites.id("furnish"),4);
            if(frames==266) api.openBookEntry(id, LastRites.id("furnish"),6);
            if(frames==270) api.openBookEntry(id, LastRites.id("guardian"),0);
            if(frames==274) api.openBookEntry(id, LastRites.id("guardian"),2);
            if(frames==278) api.openBookEntry(id, LastRites.id("haunting"),0);
            if(frames==282) api.openBookEntry(id, LastRites.id("home"),0);
            if(frames==286) api.openBookEntry(id, LastRites.id("home"),2);
            if(frames==290) api.openBookEntry(id, LastRites.id("home"),4);
            if(frames==294) api.openBookEntry(id, LastRites.id("memorial"),0);
            if(frames==298) api.openBookEntry(id, LastRites.id("offerings"),0);
            if(frames==302) api.openBookEntry(id, LastRites.id("offerings"),2);
            if(frames==306) api.openBookEntry(id, LastRites.id("paperwork"),0);
            if(frames==310) api.openBookEntry(id, LastRites.id("paperwork"),2);
            if(frames==314) api.openBookEntry(id, LastRites.id("procession"),0);
            if(frames==318) api.openBookEntry(id, LastRites.id("procession"),2);
            if(frames==322) api.openBookEntry(id, LastRites.id("raise"),0);
            if(frames==326) api.openBookEntry(id, LastRites.id("raise"),2);
            if(frames==330) api.openBookEntry(id, LastRites.id("remains"),0);
            if(frames==334) api.openBookEntry(id, LastRites.id("ruins"),0);
            if(frames==338) api.openBookEntry(id, LastRites.id("search"),0);
            if(frames==342) api.openBookEntry(id, LastRites.id("search"),2);
            if(frames==346) api.openBookEntry(id, LastRites.id("set_burial"),0);
            if(frames==350) api.openBookEntry(id, LastRites.id("set_burial"),2);
            if(frames==354) api.openBookEntry(id, LastRites.id("set_hemp"),0);
            if(frames==358) api.openBookEntry(id, LastRites.id("set_hemp"),2);
            if(frames==362) api.openBookEntry(id, LastRites.id("set_mourning"),0);
            if(frames==366) api.openBookEntry(id, LastRites.id("set_mourning"),2);
            if(frames==370) api.openBookEntry(id, LastRites.id("set_official"),0);
            if(frames==374) api.openBookEntry(id, LastRites.id("set_official"),2);
            if(frames==378) api.openBookEntry(id, LastRites.id("set_taoist"),0);
            if(frames==382) api.openBookEntry(id, LastRites.id("set_taoist"),2);
            if(frames==386) api.openBookEntry(id, LastRites.id("shrine"),0);
            if(frames==390) api.openBookEntry(id, LastRites.id("support"),0);
            if(frames==394) api.openBookEntry(id, LastRites.id("support"),2);
            if(frames==398) api.openBookEntry(id, LastRites.id("survey"),0);
            if(frames==402) api.openBookEntry(id, LastRites.id("survey"),2);
            if(frames==406) api.openBookEntry(id, LastRites.id("tools"),0);
            if(frames==410) api.openBookEntry(id, LastRites.id("tools"),2);
            if(frames==414) api.openBookEntry(id, LastRites.id("trade"),0);
            if(frames==418) api.openBookEntry(id, LastRites.id("upgrade"),0);
            if(frames==422) api.openBookEntry(id, LastRites.id("upgrade"),2);
            if (frames>440 && built) mc.stop();
            return;
        }
        if (!built || mc.player == null || mc.screen != null || !WORLD.equals(mc.getSingleplayerServer() == null ? "" : mc.getSingleplayerServer().getWorldData().getLevelName())) return;
        ++frames;
        if (BLADES.startsWith("body")) {
            mc.options.hideGui=true;
            int step=frames;
            var server=mc.getSingleplayerServer();
            if (step==8 || step==32 || step==73 || step==102 || step==139 || step==168) server.execute(()->{
                var level=server.overworld();
                var player=server.getPlayerList().getPlayers().getFirst();
                if (step==8) {
                    var base=new BlockPos(40,Y-4,0);
                    level.getStructureManager().get(LastRites.id("mortuary")).orElseThrow()
                            .placeInWorld(level,base,base,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),level.random,2);
                    level.setBlockAndUpdate(new BlockPos(49,Y+2,7),Blocks.BARRIER.defaultBlockState());
                    player.connection.teleport(49,Y+3,7.5,0,62);
                } else if (step==32) {
                    var v=net.minecraft.world.entity.EntityType.VILLAGER.create(level);
                    v.moveTo(50.15,Y,9.2,145,0);
                    v.yBodyRot=145;
                    v.setNoAi(true);
                    level.addFreshEntity(v);
                    v.hurt(level.damageSources().genericKill(),100);
                    var replica=new ServerPlayer(server,level,player.getGameProfile(),player.clientInformation());
                    replica.moveTo(47.75,Y,9,210,0);
                    replica.yBodyRot=210;
                    Corpse.leave(level,replica);
                } else {
                    for (var b:level.getEntitiesOfClass(Corpse.class,player.getBoundingBox().inflate(12))) {
                        if ((step==168)!=b.physics.villager) continue;
                        player.setShiftKeyDown(step==102);
                        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,step>=139 ?
                                new ItemStack(net.minecraft.world.item.Items.WHITE_CARPET) : ItemStack.EMPTY);
                        b.interact(player,net.minecraft.world.InteractionHand.MAIN_HAND);
                        player.setShiftKeyDown(false);
                    }
                }
            });
            if (step>=25 && step<=185)
                Screenshot.grab(mc.gameDirectory,BLADES+"-"+step+".png",mc.getMainRenderTarget(),msg -> {});
            if (step==194) mc.stop();
            return;
        }
        if (BLADES.startsWith("feng")) {
            mc.options.hideGui=true;
            int step=frames;
            var server=mc.getSingleplayerServer();
            if (step==10 || step==90 || step==160) server.execute(() -> {
                var level=server.overworld();
                var player=server.getPlayerList().getPlayers().getFirst();
                if (step==10) {
                    var base=new BlockPos(40,Y-4,0);
                    level.getStructureManager().get(LastRites.id("mortuary")).orElseThrow()
                            .placeInWorld(level,base,base,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),level.random,2);
                    level.setDayTime(6000);
                    for (var k:CorpseKind.values()) {
                        var mob=k.type.get().create(level);
                        mob.moveTo(46.3+1.8*k.ordinal(),Y,10.5,180,0);
                        mob.setYBodyRot(180); mob.setYHeadRot(180);
                        mob.setNoAi(true);
                        level.addFreshEntity(mob);
                    }
                    player.connection.teleport(49,Y,6.3,0,7);
                } else if (step==90) {
                    String[] ids={"paper_boat","paper_sedan","paper_pagoda","paper_lotus","paper_treasury","paper_gate"};
                    for (int i=0;i<6;i++) {
                        var pos=new BlockPos(46+i,Y,0);
                        level.setBlockAndUpdate(pos,Blocks.DARK_OAK_PLANKS.defaultBlockState());
                        place(level,(DecorBlock)net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(LastRites.id(ids[i])),pos.above(),Direction.NORTH);
                    }
                    player.connection.teleport(49,Y,-3,0,6);
                } else {
                    var pos=new BlockPos(48,Y,11);
                    var b=(CoffinBlock)net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(LastRites.id("coffin_red"));
                    place(level,b,pos,Direction.NORTH);
                    for (int i=0;i<6;i++) level.setBlockAndUpdate(b.offset(pos,Direction.NORTH,i,1),
                            b.defaultBlockState().setValue(DecorBlock.PART,i).setValue(CoffinBlock.LID,CoffinBlock.Lid.OPEN));
                    var c=(CoffinEntity)level.getBlockEntity(pos);
                    c.remains=new ItemStack(LastRites.REMAINS.get());
                    c.syncContents();
                    level.setBlockAndUpdate(new BlockPos(49,Y+1,10),Blocks.BARRIER.defaultBlockState());
                    player.connection.teleport(49,Y+2,10.1,0,51);
                }
            });
            if (step==77 || step==145 || step==212)
                Screenshot.grab(mc.gameDirectory,BLADES+"-"+step+".png",mc.getMainRenderTarget(),msg -> {});
            if(step==224) mc.stop();
            return;
        }
        if (BLADES.startsWith("mortuary")) {
            mc.options.hideGui = true;
            int step = frames;
            var server = mc.getSingleplayerServer();
            if (step==10 || step==84 || step==152 || step==224) server.execute(() -> {
                var level=server.overworld();
                var player=server.getPlayerList().getPlayers().getFirst();
                var base=new BlockPos(40,Y-4,0);
                if (step==10) {
                    level.getStructureManager().get(LastRites.id("mortuary")).orElseThrow()
                        .placeInWorld(level,base,base,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),level.random,2);
                    level.setBlockAndUpdate(new BlockPos(49,Y+6,-12),Blocks.BARRIER.defaultBlockState());
                    player.connection.teleport(49,Y+7,-11.5,0,14);
                    level.setDayTime(10500);
                } else if (step==84) {
                    player.connection.teleport(49,Y,5.5,0,7);
                    for (int x : new int[]{7,10}) {
                        var pos=base.offset(x,4,17);
                        Effigy.awaken(level,pos,level.getBlockState(pos),player,ItemStack.EMPTY);
                    }
                } else if (step==224) {
                    level.setDayTime(13700);
                    player.connection.teleport(49,Y,1,0,8);
                    java.util.UUID previous=null;
                    for(int i=0;i<4;i++) {
                        var j=LastRites.JIANGSHI.get().create(level);
                        j.moveTo(47.5+i,Y,6+i*2,180,0);
                        var tag=new net.minecraft.nbt.CompoundTag();
                        tag.putUUID("Leader",player.getUUID());
                        if(previous!=null) tag.putUUID("Previous",previous);
                        tag.putLong("Order",i);
                        j.escort.load(tag);
                        previous=j.getUUID();
                        level.addFreshEntity(j);
                    }
                    for(var b:level.getEntitiesOfClass(Procession.class,player.getBoundingBox().inflate(15))) b.discard();
                    for(var d:level.getEntitiesOfClass(Effigy.class,player.getBoundingBox().inflate(15))) d.discard();
                } else {
                    var bier=LastRites.PROCESSION.get().create(level);
                    bier.moveTo(49,Y+1.2,9,150,0);
                    level.addFreshEntity(bier);
                    player.connection.teleport(46,Y,5, -32, 3);
                }
            });
            if (step==74 || step==111 || step==140 || step==205 || step==246 || step==280)
                Screenshot.grab(mc.gameDirectory,BLADES+"-"+step+".png",mc.getMainRenderTarget(),msg -> {});
            if (step==296) mc.stop();
            return;
        }
        if (BLADES.startsWith("graveview")) {
            mc.options.hideGui = true;
            int step=frames;
            var server=mc.getSingleplayerServer();
            if (step==10) server.execute(() -> {
                var level=server.overworld();
                var base=new BlockPos(40,Y-4,0);
                level.getStructureManager().get(LastRites.id("graveyard")).orElseThrow()
                    .placeInWorld(level,base,base,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),level.random,2);
                level.setBlockAndUpdate(new BlockPos(47,Y+6,-1),Blocks.BARRIER.defaultBlockState());
                server.getPlayerList().getPlayers().getFirst().connection.teleport(47.5,Y+7,-.5,0,44);
                level.setDayTime(11500);
            });
            if (step==62) server.execute(() -> {
                server.overworld().setDayTime(14500);
                server.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true,server);
            });
            if (step==55 || step==150 || step==180)
                Screenshot.grab(mc.gameDirectory,BLADES+"-"+step+".png",mc.getMainRenderTarget(),msg -> {});
            if (step==195) mc.stop();
            return;
        }
        if (BLADES.startsWith("ritualseal")) {
            sealDemo(mc);
            return;
        }
        if (BLADES.startsWith("ritualcombat")) {
            combat(mc);
            return;
        }
        if (BLADES.startsWith("ritual")) {
            ritual(mc);
            return;
        }
        if (BLADES.startsWith("grip")) {
            compareGrip(mc);
            return;
        }
        if (!BLADES.isEmpty()) {
            if (frames == 20) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            if (frames == 100) {
                previousGui = mc.options.hideGui;
                mc.options.hideGui = true;
            }
            if (frames == 104) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            if (frames == 97 || frames == 131) {
                String view = frames == 97 ? "first" : "third";
                Screenshot.grab(mc.gameDirectory, "blades-" + BLADES + "-" + view + ".png", mc.getMainRenderTarget(),
                        msg -> LastRites.LOGGER.info("Sword preview: {}", msg.getString()));
            }
            if (frames == 143) {
                mc.options.hideGui = previousGui;
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            }
            if (MOTION) motion(mc);
            else if (frames == 168 && !"after".equals(BLADES)) mc.stop();
            return;
        }
        if (frames == 35) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        }
        if (frames == 68) {
            Screenshot.grab(mc.gameDirectory, "last-rites-worn.png", mc.getMainRenderTarget(),
                    message -> LastRites.LOGGER.info("Armor: {}", message.getString()));
        }
        if (frames == 77) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (frames == 126) {
            Screenshot.grab(mc.gameDirectory, "last-rites-preview.png", mc.getMainRenderTarget(),
                    message -> LastRites.LOGGER.info("Preview: {}", message.getString()));
        }
    }

    private static void sealDemo(Minecraft mc) {
        int step = frames;
        var server = mc.getSingleplayerServer();
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        if (step == 20) {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.getToasts().clear();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = server.overworld();
                player.connection.teleport(.5,Y,7.5,180,5);
                player.setItemInHand(hand,new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id("talisman"))));
                player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
                player.inventoryMenu.broadcastChanges();
                actor = LastRites.JIANGSHI.get().create(level);
                actor.moveTo(.5,Y,2.5,0,0);
                actor.setNoAi(true);
                level.addFreshEntity(actor);
            });
        }
        if (step == 42) server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            actor.setNoAi(false);
            actor.setTarget(player);
        });
        if (step == 51 && mc.gameMode.useItem(mc.player,hand).shouldSwing()) mc.player.swing(hand);
        if (step >= 34 && step <= 229)
            Screenshot.grab(mc.gameDirectory, BLADES + "-" + step + ".png", mc.getMainRenderTarget(), msg -> {});
        if (step == 235) mc.stop();
    }

    private static void combat(Minecraft mc) {
        int step = frames;
        var server = mc.getSingleplayerServer();
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        if (step == 20) {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.getToasts().clear();
        }
        if (step >= 35 && step <= 315 && (step-35)%40 == 0) server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = server.overworld();
            var item = new String[]{"sword","cash_sword","talisman","paper","banknote","joss","ingot","sword"}[(step-35)/40];
            player.setItemInHand(hand, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id(item))));
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.inventoryMenu.broadcastChanges();
            if (actor != null) actor.discard();
            actor = LastRites.JIANGSHI.get().create(level);
            actor.moveTo(.5, Y, step == 315 ? 5.3 : 3.4, 0, 0);
            actor.setNoAi(true);
            actor.setPersistenceRequired();
            level.addFreshEntity(actor);
            if (step == 235) for (int side : new int[]{-1,1}) {
                var extra = LastRites.JIANGSHI.get().create(level);
                extra.moveTo(.5+side*1.85,Y,3.15,0,0);
                extra.setNoAi(true);
                level.addFreshEntity(extra);
            }
            if (step == 275) level.getEntitiesOfClass(Jiangshi.class, new net.minecraft.world.phys.AABB(-2,Y,2,3,Y+3,5))
                    .stream().filter(j -> j != actor).forEach(Jiangshi::discard);
            player.connection.teleport(.5,Y,7.5,180,6);
        });
        if (step >= 50 && step <= 290 && (step-50)%40 == 0) {
            if (mc.gameMode.useItem(mc.player,hand).shouldSwing()) mc.player.swing(hand);
        }
        if (step == 330) {
            var target = mc.level.getEntity(actor.getId());
            if (target != null) mc.gameMode.attack(mc.player,target);
            mc.player.swing(hand);
        }
        if (step == 354) server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            actor.moveTo(.5,Y,5.75,0,0);
            actor.setNoAi(false);
            actor.setTarget(player);
        });
        if (step == (STAGE ? 416 : 406)) server.execute(() -> actor.setNoAi(true));
        if (STAGE && step >= 445) angles(mc,step);
        int end=STAGE ? 678 : 445;
        if (step >= 40 && step <= end)
            Screenshot.grab(mc.gameDirectory, BLADES + "-" + step + ".png", mc.getMainRenderTarget(), msg -> {});
        if (step == end+5) mc.stop();
    }

    private static void angles(Minecraft mc, int step) {
        var server = mc.getSingleplayerServer();
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        var off = net.minecraft.world.InteractionHand.OFF_HAND;
        if (step==445 || step==491 || step==535 || step==575 || step==617) {
            mc.options.setCameraType(step==617 ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT
                    : net.minecraft.client.CameraType.FIRST_PERSON);
            if (step<535) {
                var camera=new ArmorStand(mc.level,3.65,Y,3.58);
                camera.moveTo(3.65,Y-.12,3.58,52,7);
                camera.yHeadRot=camera.yHeadRotO=52;
                camera.setOldPosAndRot();
                mc.setCameraEntity(camera);
            } else mc.setCameraEntity(mc.player);
            mc.options.hideGui=step<535 || step>=617;
            server.execute(() -> {
                var player=server.getPlayerList().getPlayers().getFirst();
                var level=server.overworld();
                player.setGameMode(GameType.CREATIVE);
                player.connection.teleport(.5,Y,7.5,180,step==617 ? -8 : 6);
                var sword=new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        LastRites.id(step==445 || step==575 ? "sword" : "cash_sword")));
                player.setItemInHand(main,step==575 ? ItemStack.EMPTY : sword);
                player.setItemInHand(off,step==575 ? sword : ItemStack.EMPTY);
                player.inventoryMenu.broadcastChanges();
                actor.discard();
                if (step>=535 && step<617) {
                    actor=LastRites.JIANGSHI.get().create(level);
                    actor.moveTo(.5,Y,step==535 ? 5.2 : 3.5,0,0);
                    actor.setNoAi(true);
                    level.addFreshEntity(actor);
                }
            });
        }
        if (step==461 || step==508 || step==593 || step==633) {
            var hand=step==593 ? off : main;
            if (mc.gameMode.useItem(mc.player,hand).shouldSwing()) mc.player.swing(hand);
        }
        if (step==550) {
            var target=mc.level.getEntity(actor.getId());
            if (target!=null) mc.gameMode.attack(mc.player,target);
            mc.player.swing(main);
        }
    }

    private static void ritual(Minecraft mc) {
        int step = frames;
        if (step == 20) {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.getToasts().clear();
        }
        var server = mc.getSingleplayerServer();
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        if (step >= 40 && step <= 250 && (step - 40) % 35 == 0) server.execute(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var item = new String[]{"sword","cash_sword","talisman","paper","banknote","joss","ingot"}[(step-40)/35];
            player.setItemInHand(hand, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id(item))));
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.inventoryMenu.broadcastChanges();
        });
        if (step >= 51 && step <= 261 && (step-51)%35 == 0) {
            if (step < 100) mc.player.swing(hand);
            else if (mc.gameMode.useItem(mc.player, hand).shouldSwing()) mc.player.swing(hand);
        }
        if (step == 295 || step == 321 || step == 382 || step == 425) server.execute(() -> {
            var level = server.overworld();
            var player = server.getPlayerList().getPlayers().getFirst();
            if (step == 295) {
                var block = LastRites.DECOR.stream().map(entry -> entry.get()).filter(b -> b.name.equals("coffin_red")).findFirst().orElseThrow();
                place(level, block, COFFIN, Direction.SOUTH);
                player.setItemInHand(hand, ItemStack.EMPTY);
                player.connection.teleport(4.6, Y, 6.8, 129, 4);
            } else if (step == 321) {
                var hit = new net.minecraft.world.phys.BlockHitResult(COFFIN.getCenter(), Direction.UP, COFFIN, false);
                level.getBlockState(COFFIN).useItemOn(new ItemStack(LastRites.EGG.get()), level, player, hand, hit);
            } else if (step == 382) {
                level.getEntitiesOfClass(Jiangshi.class, new net.minecraft.world.phys.AABB(COFFIN).inflate(6)).forEach(Jiangshi::discard);
                var pos = COFFIN.north(2);
                level.getBlockState(pos).useWithoutItem(level, player, new net.minecraft.world.phys.BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
            } else player.stopRiding();
        });
        if (step == 290) mc.options.hideGui = true;
        if (step == 62 || step == 97) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.swing(hand);
        }
        if (step == 73 || step == 108) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (step == 381) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(135);
            mc.player.setXRot(30);
        }
        if (step == 414) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if ((BLADES.startsWith("ritualfilm") && step >= 42 && step <= 413) || (step >= 51 && step <= 283 && ((step-51)%35 == 3 || (step-51)%35 == 11))
                || (step >= 324 && step <= 376 && step%5 == 0) || step == 409 || step == 397)
            Screenshot.grab(mc.gameDirectory, BLADES + "-" + step + ".png", mc.getMainRenderTarget(), msg -> {});
        if (step == 435) {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.stop();
        }
    }

    private static void compareGrip(Minecraft mc) {
        if (frames == 20) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.guiScale().set(4);
            mc.resizeDisplay();
        }
        if (frames == 26 || frames == 82 || frames == 138) {
            int step = frames;
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var main = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id(step == 138 ? "cash_sword" : "sword"));
                var off = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id(step == 138 ? "sword" : "cash_sword"));
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(step == 26 ? net.minecraft.world.item.Items.NETHERITE_SWORD : main));
                player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(step == 26 ? net.minecraft.world.item.Items.NETHERITE_SWORD : off));
                player.inventoryMenu.broadcastChanges();
            });
        }
        if (frames == 60 || frames == 100) mc.getToasts().clear();
        if (frames == 76 || frames == 132 || frames == 188)
            Screenshot.grab(mc.gameDirectory, BLADES + "-" + frames + ".png", mc.getMainRenderTarget(),
                    msg -> LastRites.LOGGER.info("Grip preview: {}", msg.getString()));
        if (frames == 198) mc.stop();
    }

    private static void motion(Minecraft mc) {
        if (frames == 82) mc.getToasts().clear();
        if (frames == 160) mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (frames == 178) mc.player.swing(net.minecraft.world.InteractionHand.OFF_HAND);
        if (frames == 198) {
            mc.options.hideGui = true;
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                var level = server.overworld();
                var player = server.getPlayerList().getPlayers().getFirst();
                var block = LastRites.DECOR.stream().map(entry -> entry.get()).filter(b -> b.name.equals("coffin_black")).findFirst().orElseThrow();
                place(level, block, COFFIN, Direction.SOUTH);
                actor = LastRites.JIANGSHI.get().create(level);
                actor.moveTo(3.45, Y, 2.1, 0, 0);
                actor.setNoAi(true);
                actor.setPersistenceRequired();
                level.addFreshEntity(actor);
                player.connection.teleport(3.5, Y, 7.5, 151, 14);
            });
        }
        if (frames == 230 || frames == 272) {
            boolean opening = frames == 230;
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                var level = server.overworld();
                var pos = opening ? COFFIN.west().north(2) : COFFIN;
                var hit = new net.minecraft.world.phys.BlockHitResult(pos.getCenter(), Direction.UP, pos, false);
                level.getBlockState(pos).useWithoutItem(level, server.getPlayerList().getPlayers().getFirst(), hit);
                if (opening) actor.triggerAnim("motion", "strike");
            });
        }
        if (frames == 163 || frames == 181 || frames == 226 || frames == 236 || frames == 239 ||
                frames == 256 || frames == 279 || frames == 297 ||
                (BLADES.startsWith("motion-film") && frames >= 145 && frames <= 300)) {
            Screenshot.grab(mc.gameDirectory, BLADES + "-" + frames + ".png", mc.getMainRenderTarget(),
                    msg -> LastRites.LOGGER.info("Motion preview: {}", msg.getString()));
        }
        if (frames == 310) {
            mc.options.hideGui = previousGui;
            mc.stop();
        }
    }

    @SubscribeEvent
    public static void prepare(ServerTickEvent.Post event) {
        if (!opened || built || !WORLD.equals(event.getServer().getWorldData().getLevelName())) return;
        var players = event.getServer().getPlayerList().getPlayers();
        if (players.isEmpty() || event.getServer().getTickCount() < 15) return;
        ServerLevel level = event.getServer().overworld();
        ServerPlayer player = players.getFirst();
        if (BLADES.equals("sites")) {
            var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
            var sites = sets.get(LastRites.id("ritual_sites"));
            var grid=(net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement)sites.placement();
            var state=level.getChunkSource().getGeneratorState();
            var results=new java.util.HashMap<String,Integer>();
            var areas=new java.util.ArrayList<net.minecraft.world.level.levelgen.structure.BoundingBox>();
            var registry=level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            int tried=0;
            for (int x=-6;x<6;x++) for(int z=-6;z<6;z++) {
                if(results.size()==3 && areas.size()>=12) break;
                var at=grid.getPotentialStructureChunk(level.getSeed(),x*grid.spacing(),z*grid.spacing());
                if(!grid.isStructureChunk(state,at.x,at.z)) continue;
                tried++;
                var chunk=level.getChunk(at.x,at.z,net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS);
                for(var start:chunk.getAllStarts().values()) {
                    if (!start.isValid()) continue;
                    var key=registry.getKey(start.getStructure());
                    if (!key.getNamespace().equals("lastrites")) continue;
                    var box=start.getBoundingBox();
                    for (var prev:areas) if(prev.intersects(box.minX(),box.minZ(),box.maxX(),box.maxZ()))
                        LastRites.LOGGER.error("SITE OVERLAP {}",box);
                    results.merge(key.getPath(),1,Integer::sum);
                    areas.add(box);
                }
            }
            LastRites.LOGGER.info("SITE CHECK {} candidates, {} actual starts {}",tried,areas.size(),results);
            built=true;
            return;
        }
        level.setDayTime(5500);
        level.setDefaultSpawnPos(new BlockPos(0,Y,7),180);
        if (STAGE) {
            var base=new BlockPos(-7,Y-4,-6);
            level.getStructureManager().get(LastRites.id("graveyard")).orElseThrow().placeInWorld(level,base,base,
                    new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),level.random,2);
            level.setDayTime(12950);
            for (int x : new int[]{-2,2}) {
                level.setBlockAndUpdate(new BlockPos(x,Y+1,5),Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x,Y,5),Blocks.AIR.defaultBlockState());
            }
            level.setBlockAndUpdate(new BlockPos(0,Y,6),Blocks.AIR.defaultBlockState());
            for (int x : new int[]{-4,4}) for (int z : new int[]{2,7}) {
                level.setBlockAndUpdate(new BlockPos(x,Y,z),Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x,Y+1,z),Blocks.LANTERN.defaultBlockState());
            }
            for (int i=0;i<4;i++) {
                var garment=LastRites.CLOTHING.get(i).get();
                player.setItemSlot(garment.getEquipmentSlot(),new ItemStack(garment));
            }
            player.connection.teleport(.5,Y,7.5,180,6);
            built=true;
            return;
        }
        for (int z = -27; z <= 14; z++) {
            for (int x = -21; x <= 21; x++) {
                var floor = Math.abs(x)==21 || z==-27 || z==14 ? Blocks.POLISHED_DEEPSLATE :
                        (z==0 || z==-5 || z==-10 || z==-15 || z==-20 || z==-25) ? Blocks.STRIPPED_SPRUCE_WOOD :
                        Math.abs(x)<=1 ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS;
                level.setBlockAndUpdate(new BlockPos(x,Y-1,z),floor.defaultBlockState());
            }
        }
        testDecor(level);
        for (int i=0;i<LastRites.DECOR.size();i++) {
            DecorBlock block=LastRites.DECOR.get(i).get();
            place(level,block,new BlockPos((i%7-3)*5+block.width/2,Y,-4-i/7*5),Direction.SOUTH);
        }
        for (int i=0;i<5;i++) {
            var mannequin=new ArmorStand(level, (i-2)*2+.5,Y,.5);
            mannequin.setYRot(0);
            for (int j=0;j<4;j++) {
                Garment item=LastRites.CLOTHING.get(i*4+j).get();
                mannequin.setItemSlot(item.getEquipmentSlot(),new ItemStack(item));
                if (i==0) player.setItemSlot(item.getEquipmentSlot(),new ItemStack(item));
                else player.getInventory().setItem(9+(i-1)*4+j,new ItemStack(item));
            }
            level.addFreshEntity(mannequin);
        }
        for (int i=0;i<LastRites.HANDHELD.size();i++) {
            int x=i%12-5, y=Y+2-i/12;
            level.setBlockAndUpdate(new BlockPos(x,y,13), Blocks.DARK_OAK_PLANKS.defaultBlockState());
            var frame=new ItemFrame(level,new BlockPos(x,y,12),Direction.NORTH);
            frame.setItem(new ItemStack(LastRites.HANDHELD.get(i).get()));
            level.addFreshEntity(frame);
        }
        var mob=LastRites.JIANGSHI.get().create(level);
        mob.moveTo(6.5,Y,.5,0,0);
        mob.setYBodyRot(0);
        mob.setYHeadRot(0);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        int i=0;
        for (var name : new String[]{"sword","talisman","suona","bell","coffin_black","wreath_white","joss","jiangshi_spawn_egg"}) {
            player.getInventory().setItem(++i,new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id(name))));
        }
        if (!BLADES.isEmpty()) {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id("sword"))));
            var cash = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id("cash_sword")));
            player.setItemSlot(EquipmentSlot.OFFHAND, cash);
            player.getInventory().setItem(1, cash.copy());
        }
        player.inventoryMenu.broadcastChanges();
        if (BLADES.startsWith("grip")) player.connection.teleport(6.5,Y,7.5,-90,-6.2f);
        else player.connection.teleport(.5,Y,7.5,180,5);
        if (BLADES.isEmpty()) player.sendSystemMessage(Component.literal("身后事   ·   F5 查看试穿   /   右侧为僵尸   /   身后为手持物品   /   前方为陈设区"));
        LastRites.LOGGER.info("SHOWROOM READY {} | {} garments, {} decor, {} handheld",WORLD,
                LastRites.CLOTHING.size(),LastRites.DECOR.size(),LastRites.HANDHELD.size());
        built=true;
    }

    private static void place(ServerLevel level, DecorBlock block, BlockPos pos, Direction dir) {
        var state=block.defaultBlockState().setValue(DecorBlock.FACING,dir);
        level.setBlockAndUpdate(pos,state);
        block.setPlacedBy(level,pos,state,null,new ItemStack(block));
        for (int i=0;i<block.count;i++) {
            var part=level.getBlockState(block.offset(pos,dir,i,1));
            if (!part.is(block) || part.getValue(DecorBlock.FACING)!=dir || part.getOptionalValue(DecorBlock.PART).orElse(0)!=i)
                throw new IllegalStateException("Placement failed for "+block.name+" #"+i);
        }
    }

    private static void testDecor(ServerLevel level) {
        BlockPos base=new BlockPos(0,Y+5,0);
        for (var entry:LastRites.DECOR) {
            var block=entry.get();
            for (var dir:Direction.Plane.HORIZONTAL) {
                place(level,block,base,dir);
                level.removeBlock(block.offset(base,dir,block.count-1,1),false);
                for (int n=0;n<block.count;n++)
                    if (!level.isEmptyBlock(block.offset(base,dir,n,1))) throw new IllegalStateException("Leftover "+block.name);
            }
        }
        LastRites.LOGGER.info("Checked placement and teardown of all {} decorations in four directions",LastRites.DECOR.size());
    }
}






