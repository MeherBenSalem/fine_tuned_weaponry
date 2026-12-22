package io.nightbeam.runeborn.core.client.screen;

import io.nightbeam.runeborn.core.client.ClientState;
import io.nightbeam.runeborn.core.client.RbScreen;
import io.nightbeam.runeborn.core.lang.Lang;
import io.nightbeam.runeborn.core.net.Packets;
import io.nightbeam.runeborn.core.net.Packets.ShrineAction;
import io.nightbeam.runeborn.core.player.PlayerData;
import io.nightbeam.runeborn.core.shrine.ShrineNames;
import io.nightbeam.runeborn.core.shrine.ShrineRecord;
import io.nightbeam.runeborn.core.ui.Canvas;
import io.nightbeam.runeborn.core.ui.Theme;
import io.nightbeam.runeborn.core.ui.Ui;

/** Names one kindled shrine, then goes back to the shrine menu. */
public final class RenameScreen extends RbScreen {
    private static final int KEY_ESCAPE = 256;
    private static final int KEY_ENTER = 257;
    private static final int KEY_NUMPAD_ENTER = 335;
    private static final int W = 250;
    private static final int H = 112;

    private final ShrineScreen back;
    private final ShrineRecord shrine;
    private final TextBox box;
    private int left;
    private int top;

    RenameScreen(ShrineScreen back, ShrineRecord shrine) {
        this.back = back;
        this.shrine = shrine.copy();
        this.box = new TextBox(ShrineNames.MAX_LENGTH, ShrineNames.clean(shrine.name));
    }

    @Override
    protected void init() {
        left = width / 2 - W / 2;
        top = height / 2 - H / 2;
        box.place(left + 15, top + 39, W - 30, 10);
    }

    @Override
    public TextBox textBox() {
        return box;
    }

    @Override
    public void render(Canvas c, int mx, int my, float partial) {
        clearHotspots();
        Kit.backdrop(c);
        Ui.panel(c, left, top, W, H);
        Kit.header(c, c.tr(Lang.RENAME_TITLE), left + 10, top + 8, W - 20);
        Ui.softPanel(c, left + 10, top + 34, W - 20, 18);
        Ui.paragraph(c, c.tr(Lang.RENAME_HINT), left + 10, top + 58, W - 20, Theme.TEXT_DIM);
        int bw = 70;
        int by = top + H - 22;
        int save = left + W - 10 - bw;
        int cancel = save - 6 - bw;
        Ui.button(c, save, by, bw, 15, c.tr(Lang.CONFIRM), Ui.hit(mx, my, save, by, bw, 15), true);
        hot(save, by, bw, 15, this::save);
        Ui.button(c, cancel, by, bw, 15, c.tr(Lang.CANCEL), Ui.hit(mx, my, cancel, by, bw, 15), true);
        hot(cancel, by, bw, 15, () -> host.open(back));
    }

    private void save() {
        PlayerData d = ClientState.data();
        int index = d == null ? -1 : d.shrineIndex(shrine.dimension, shrine.x, shrine.y, shrine.z);
        if (index >= 0) {
            host.send(Packets.shrine(ShrineAction.RENAME, index, 0, ShrineNames.clean(box.value)));
        }
        host.open(back);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return clickHotspot(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key) {
        if (key == KEY_ENTER || key == KEY_NUMPAD_ENTER) {
            save();
            return true;
        }
        if (key == KEY_ESCAPE) {
            host.open(back);
            return true;
        }
        return false;
    }

    @Override
    public String titleKey() {
        return Lang.RENAME_TITLE;
    }
}
