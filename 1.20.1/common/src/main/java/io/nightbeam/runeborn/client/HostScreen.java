package io.nightbeam.runeborn.client;

import io.nightbeam.runeborn.core.client.RbScreen;
import io.nightbeam.runeborn.core.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Vanilla screen that hosts a version-independent {@link RbScreen}. */
public final class HostScreen extends Screen {
    private final RbScreen inner;
    private EditBox box;

    public HostScreen(RbScreen inner) {
        super(Component.translatable(inner.titleKey()));
        this.inner = inner;
    }

    @Override
    protected void init() {
        inner.attach(RbClient.HOST, width, height);
        RbScreen.TextBox field = inner.textBox();
        box = null;
        if (field != null) {
            box = new EditBox(font, field.x, field.y, field.w, field.h, title);
            box.setBordered(false);
            box.setTextColor(Theme.TEXT);
            box.setMaxLength(field.maxLength);
            box.setValue(field.value);
            box.setResponder(value -> field.value = value);
            addWidget(box);
            setInitialFocus(box);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        inner.render(new VanillaCanvas(graphics, partialTick), mouseX, mouseY, partialTick);
        if (box != null) {
            box.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return inner.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return inner.mouseScrolled(mouseX, mouseY, delta) || super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (inner.keyPressed(keyCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        inner.tick();
        if (box != null) {
            box.tick();
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return inner.closeOnEscape();
    }

    @Override
    public void onClose() {
        inner.onClose();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public RbScreen inner() {
        return inner;
    }
}
