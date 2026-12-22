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

import java.util.ArrayList;
import java.util.List;

/** Client-side engraving screen for customising text, layout, and ink color on a gravestone. */
final class GravestoneScreen extends Screen {
    private static final String[] COLOR_KEYS = {
            "lastrites.grave.color.ink",
            "lastrites.grave.color.gold",
            "lastrites.grave.color.cinnabar",
            "lastrites.grave.color.jade"
    };

    private final BlockPos pos;
    private final String[] lines;
    private boolean vertical;
    private int inkColor;
    private final EditBox[] boxes = new EditBox[GravestoneEntity.MAX_LINES];
    private Button layoutButton;
    private Button colorButton;

    private GravestoneScreen(BlockPos pos, String[] initial, boolean vertical, int inkColor) {
        super(Component.translatable("lastrites.grave.edit.title"));
        this.pos = pos;
        this.lines = initial;
        this.vertical = vertical;
        this.inkColor = inkColor;
    }

    static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level.getBlockEntity(pos) instanceof GravestoneEntity ge) {
            mc.setScreen(new GravestoneScreen(pos, ge.inscription(), ge.isVertical(), ge.inkColor()));
        }
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int cy = height / 2;
        int boxLeft = cx - 34;
        int boxWidth = 152;
        int startY = cy - 58;

        for (int i = 0; i < GravestoneEntity.MAX_LINES; i++) {
            final int idx = i;
            EditBox box = new EditBox(font, boxLeft, startY + i * 24, boxWidth, 18,
                    Component.translatable("lastrites.grave.edit.line", i + 1));
            box.setMaxLength(GravestoneEntity.MAX_LINE_LENGTH);
            box.setValue(lines[i] == null ? "" : lines[i]);
            box.setResponder(text -> lines[idx] = text);
            addRenderableWidget(box);
            boxes[i] = box;
        }
        setInitialFocus(boxes[0]);

        layoutButton = addRenderableWidget(Button.builder(layoutLabel(), btn -> {
            vertical = !vertical;
            btn.setMessage(layoutLabel());
        }).bounds(boxLeft, startY + 102, 74, 20).build());

        colorButton = addRenderableWidget(Button.builder(colorLabel(), btn -> {
            inkColor = (inkColor + 1) % GravestoneEntity.INK_COLORS.length;
            btn.setMessage(colorLabel());
        }).bounds(boxLeft + 78, startY + 102, 74, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("lastrites.grave.edit.clear"), btn -> {
            for (int i = 0; i < GravestoneEntity.MAX_LINES; i++) {
                lines[i] = "";
                boxes[i].setValue("");
            }
        }).bounds(cx - 118, startY + 130, 74, 20).build());

        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, btn -> onClose())
                .bounds(cx - 38, startY + 130, 74, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("lastrites.grave.edit.done"), btn -> saveAndClose())
                .bounds(cx + 42, startY + 130, 76, 20).build());
    }

    private Component layoutLabel() {
        return Component.translatable(vertical ? "lastrites.grave.layout.vertical" : "lastrites.grave.layout.horizontal");
    }

    private Component colorLabel() {
        return Component.translatable(COLOR_KEYS[inkColor]);
    }

    private void saveAndClose() {
        List<String> out = new ArrayList<>(GravestoneEntity.MAX_LINES);
        for (int i = 0; i < GravestoneEntity.MAX_LINES; i++) {
            out.add(GravestoneEntity.sanitizeLine(boxes[i].getValue()));
        }
        PacketDistributor.sendToServer(new GravestoneEntity.SaveInscription(pos, out, vertical, inkColor));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            for (int i = 0; i < GravestoneEntity.MAX_LINES; i++) {
                if (boxes[i].isFocused()) {
                    if (i < GravestoneEntity.MAX_LINES - 1) {
                        setFocused(boxes[i + 1]);
                    } else {
                        saveAndClose();
                    }
                    return true;
                }
            }
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
            for (int i = 0; i < GravestoneEntity.MAX_LINES; i++) {
                if (boxes[i].isFocused()) {
                    int next = (i + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : GravestoneEntity.MAX_LINES - 1)) % GravestoneEntity.MAX_LINES;
                    setFocused(boxes[next]);
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui, mouseX, mouseY, partialTick);

        int cx = width / 2;
        int cy = height / 2;
        int panelX = cx - 130;
        int panelY = cy - 86;
        int panelW = 260;
        int panelH = 192;

        // Outer dark stone modal frame
        gui.fill(panelX - 2, panelY - 2, panelX + panelW + 2, panelY + panelH + 2, 0xFF1A1B20);
        gui.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xE82A2C33);
        gui.renderOutline(panelX, panelY, panelW, panelH, 0xFF6B6F7A);

        gui.drawCenteredString(font, title, cx, panelY + 10, 0xFFE6E0D0);

        // Miniature gravestone preview on the left
        int stoneX = cx - 116;
        int stoneY = cy - 58;
        int stoneW = 70;
        int stoneH = 122;
        // Stone cap & plinth silhouette
        gui.fill(stoneX + 8, stoneY - 4, stoneX + stoneW - 8, stoneY, 0xFF6D6C6A);
        gui.fill(stoneX, stoneY, stoneX + stoneW, stoneY + stoneH, 0xFF8C8A85);
        gui.renderOutline(stoneX, stoneY, stoneW, stoneH, 0xFF4F4E4B);
        gui.fill(stoneX + 4, stoneY + 4, stoneX + stoneW - 4, stoneY + stoneH - 4, 0xFF9B9994);
        gui.fill(stoneX - 4, stoneY + stoneH, stoneX + stoneW + 4, stoneY + stoneH + 5, 0xFF5D5C5A);

        renderPreviewText(gui, stoneX + 6, stoneY + 8, stoneW - 12, stoneH - 16);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void renderPreviewText(GuiGraphics gui, int x0, int y0, int w, int h) {
        boolean any = false;
        for (String s : lines) {
            if (s != null && !s.isBlank()) { any = true; break; }
        }
        int color = 0xFF000000 | GravestoneEntity.INK_COLORS[inkColor];
        if (!any) {
            // Default stone hint
            String[] def = {"先", "人", "之", "墓"};
            int cx = x0 + w / 2;
            int sy = y0 + (h - def.length * 14) / 2;
            for (int i = 0; i < def.length; i++) {
                gui.drawString(font, def[i], cx - font.width(def[i]) / 2, sy + i * 14, 0x88323238, false);
            }
            return;
        }
        gui.enableScissor(x0, y0, x0 + w, y0 + h);
        if (vertical) {
            List<List<String>> cols = new ArrayList<>();
            for (String s : lines) {
                if (s == null || s.isBlank()) continue;
                List<String> chars = new ArrayList<>();
                s.codePoints().forEach(cp -> chars.add(new String(Character.toChars(cp))));
                if (!chars.isEmpty()) cols.add(chars);
            }
            int colStep = Math.max(10, Math.min(15, w / Math.max(1, cols.size())));
            int rightX = x0 + w / 2 + (cols.size() - 1) * colStep / 2;
            for (int c = 0; c < cols.size(); c++) {
                var col = cols.get(c);
                int charStep = Math.max(8, Math.min(12, h / Math.max(1, col.size())));
                int sy = y0 + (h - col.size() * charStep) / 2;
                int cx = rightX - c * colStep;
                for (int r = 0; r < col.size(); r++) {
                    String ch = col.get(r);
                    gui.drawString(font, ch, cx - font.width(ch) / 2, sy + r * charStep, color, false);
                }
            }
        } else {
            List<String> active = new ArrayList<>();
            for (String s : lines) if (s != null && !s.isBlank()) active.add(s);
            int sy = y0 + (h - active.size() * 14) / 2;
            for (int i = 0; i < active.size(); i++) {
                String line = active.get(i);
                gui.drawString(font, line, x0 + (w - font.width(line)) / 2, sy + i * 14, color, false);
            }
        }
        gui.disableScissor();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
