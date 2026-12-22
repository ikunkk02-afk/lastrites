package com.shouyun.lastrites;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Client-side screen to choose default portrait or a black-and-white player avatar for `lastrites:photo`. */
final class PhotoScreen extends Screen {
    private final BlockPos pos;
    private String name;
    private EditBox nameBox;

    private PhotoScreen(BlockPos pos, String initialName) {
        super(Component.translatable("lastrites.photo.edit.title"));
        this.pos = pos;
        this.name = initialName == null ? "" : initialName;
    }

    static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level.getBlockEntity(pos) instanceof PhotoEntity pe) {
            mc.setScreen(new PhotoScreen(pos, pe.ownerName()));
        }
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int cy = height / 2;

        nameBox = new EditBox(font, cx - 96, cy - 28, 192, 20, Component.translatable("lastrites.photo.edit.hint"));
        nameBox.setMaxLength(16);
        nameBox.setValue(name);
        nameBox.setHint(Component.translatable("lastrites.photo.edit.hint"));
        nameBox.setResponder(s -> name = s);
        addRenderableWidget(nameBox);
        setInitialFocus(nameBox);

        addRenderableWidget(Button.builder(Component.translatable("lastrites.photo.edit.self"), btn -> {
            if (minecraft != null && minecraft.player != null) {
                applyAndClose(minecraft.player.getGameProfile().getName());
            }
        }).bounds(cx - 96, cy + 2, 94, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("lastrites.photo.edit.default"), btn ->
                applyAndClose("")
        ).bounds(cx + 2, cy + 2, 94, 20).build());

        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, btn -> onClose())
                .bounds(cx - 96, cy + 30, 94, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("lastrites.photo.edit.apply"), btn ->
                applyAndClose(nameBox.getValue())
        ).bounds(cx + 2, cy + 30, 94, 20).build());
    }

    private void applyAndClose(String targetName) {
        PacketDistributor.sendToServer(new PhotoEntity.SetPortrait(pos, PhotoEntity.sanitizePlayerName(targetName)));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            applyAndClose(nameBox.getValue());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui, mouseX, mouseY, partialTick);
        int cx = width / 2;
        int cy = height / 2;
        int panelX = cx - 114;
        int panelY = cy - 64;
        int panelW = 228;
        int panelH = 128;

        gui.fill(panelX - 2, panelY - 2, panelX + panelW + 2, panelY + panelH + 2, 0xFF141519);
        gui.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xE826282F);
        gui.renderOutline(panelX, panelY, panelW, panelH, 0xFF6B6F7A);

        gui.drawCenteredString(font, title, cx, panelY + 10, 0xFFE6E0D0);
        gui.drawCenteredString(font, Component.translatable("lastrites.photo.edit.subtitle"), cx, panelY + 23, 0xFFB0ACA2);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
