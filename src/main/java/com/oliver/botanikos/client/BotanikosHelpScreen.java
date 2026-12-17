package com.oliver.botanikos.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

@Environment(EnvType.CLIENT)
final class BotanikosHelpScreen extends Screen {
    private static final String PROJECT = "https://github.com/erydon-mod/botanikos";
    private static final Identifier PLAQUE = new Identifier("botanikos", "textures/gui/botanikos-logo-gui.png");
    private static final int FRAME_WIDTH = 256;
    private static final int FRAME_HEIGHT = 70;
    private static final int COLUMNS = 8;
    private static final int FRAME_COUNT = 152;
    private static final int PANEL_HEIGHT = 166;
    private final Screen parent;

    BotanikosHelpScreen(Screen parent) {
        super(Text.translatable("screen.botanikos.help"));
        this.parent = parent;
    }

    private int panelWidth() {
        return Math.min(260, width - 24);
    }

    @Override
    protected void init() {
        int top = (height - PANEL_HEIGHT) / 2;
        int buttonWidth = panelWidth() - 40;
        int x = (width - buttonWidth) / 2;
        addLink(x, top + 79, buttonWidth, "button.botanikos.guide", PROJECT + "#readme");
        addLink(x, top + 103, buttonWidth, "button.botanikos.issues", PROJECT + "/issues");
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"), button -> close())
            .dimensions(x, top + 136, buttonWidth, 20).build());
    }

    private void addLink(int x, int y, int width, String label, String url) {
        addDrawableChild(ButtonWidget.builder(Text.translatable(label), button -> ConfirmLinkScreen.open(url, this, false))
            .dimensions(x, y, width, 20).tooltip(Tooltip.of(Text.literal(url))).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        int left = (width - panelWidth()) / 2;
        int top = (height - PANEL_HEIGHT) / 2;
        int right = left + panelWidth();
        context.fill(left, top, right, top + PANEL_HEIGHT, 0xFFB79960);
        context.fill(left + 1, top + 1, right - 1, top + PANEL_HEIGHT - 1, 0xFF14211B);
        drawPlaque(context, top + 10);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + 60, 0xFFF1DBAF);
        super.render(context, mouseX, mouseY, delta);
    }

    private void drawPlaque(DrawContext context, int top) {
        // Select a frame from the same cached texture on every draw, as in ERYDON.
        int frame = (int) ((Util.getMeasuringTimeMs() / 50L) % FRAME_COUNT);
        int h = Math.min(42, (panelWidth() - 24) * FRAME_HEIGHT / FRAME_WIDTH);
        int w = h * FRAME_WIDTH / FRAME_HEIGHT;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        context.drawTexture(PLAQUE, (width - w) / 2, top, w, h,
            (float) ((frame % COLUMNS) * FRAME_WIDTH), (float) ((frame / COLUMNS) * FRAME_HEIGHT),
            FRAME_WIDTH, FRAME_HEIGHT, FRAME_WIDTH * COLUMNS, FRAME_HEIGHT * (FRAME_COUNT / COLUMNS));
        RenderSystem.disableBlend();
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }
}
