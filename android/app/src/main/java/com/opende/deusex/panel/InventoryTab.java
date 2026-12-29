package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** The original's inventory grid, with ammunition and credits beside it. */
final class InventoryTab extends LinearLayout implements Tab, GridView.DragListener {
    private final GridView grid;
    private final TextView credits;
    private final LinearLayout ammo;
    /** Covers the ammunition while an item is dragged. */
    private final LinearLayout beltPage;
    private final BeltTargets belt;
    private final int[] gridPlace = new int[2];
    private final int[] otherPlace = new int[2];
    private String shownAmmo;

    InventoryTab(Context context, DetailSheet sheet) {
        super(context);
        FrameLayout window = new FrameLayout(context);
        window.setBackground(Ui.frame(Frame.Kind.PANEL));
        window.setPadding(Ui.px(28), Ui.px(26), Ui.px(28), Ui.px(26));
        grid = new GridView(context, sheet, this);
        window.addView(grid);
        addView(window, new LayoutParams(Ui.px(762), LayoutParams.MATCH_PARENT));

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        list.setBackground(Ui.frame(Frame.Kind.PANEL));
        list.setPadding(Ui.px(30), Ui.px(30), Ui.px(30), Ui.px(30));
        credits = Ui.heading(context, "");
        list.addView(credits);
        TextView title = Ui.heading(context, "Ammunition");
        title.setPadding(0, Ui.px(24), 0, Ui.px(12));
        list.addView(title);
        ammo = new LinearLayout(context);
        ammo.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(ammo);
        list.addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        TextView hint = Ui.text(context, 2, Ui.TEXT_DIM);
        hint.setText("Tap to equip or use.\nDrag to move.\nHold for details, belt and drop.");
        list.addView(hint);
        LayoutParams params = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
        params.leftMargin = Ui.px(8);

        beltPage = new LinearLayout(context);
        beltPage.setOrientation(VERTICAL);
        beltPage.setBackground(new LayerDrawable(new Drawable[] {new ColorDrawable(Ui.BACKGROUND), Ui.frame(Frame.Kind.PANEL)}));
        beltPage.setPadding(Ui.px(30), Ui.px(30), Ui.px(30), Ui.px(30));
        beltPage.addView(Ui.heading(context, "Item belt"));
        TextView beltHint = Ui.text(context, 2, Ui.TEXT_DIM);
        beltHint.setText("Drop it on a slot, or move it in the grid.");
        beltHint.setPadding(0, Ui.px(12), 0, Ui.px(20));
        beltPage.addView(beltHint);
        belt = new BeltTargets(context);
        beltPage.addView(belt, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        beltPage.setVisibility(INVISIBLE);
        FrameLayout pages = new FrameLayout(context);
        pages.addView(list);
        pages.addView(beltPage);
        addView(pages, params);
    }

    @Override
    public void onDrag(ItemDrag drag) {
        // The key ring has a belt slot of its own and no other.
        boolean canAssign = drag != null && drag.item.optBoolean("canDrop");
        beltPage.setVisibility(canAssign ? VISIBLE : INVISIBLE);
        if (drag == null) {
            belt.hover(-1, -1);
        }
        invalidate();
    }

    @Override
    public int beltSlotAt(float x, float y) {
        grid.getLocationInWindow(gridPlace);
        belt.getLocationInWindow(otherPlace);
        return belt.hover(x + gridPlace[0] - otherPlace[0], y + gridPlace[1] - otherPlace[1]);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        grid.getLocationInWindow(gridPlace);
        getLocationInWindow(otherPlace);
        canvas.save();
        canvas.translate(gridPlace[0] - otherPlace[0], gridPlace[1] - otherPlace[1]);
        grid.drawDragged(canvas);
        canvas.restore();
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "inventory";
    }

    @Override
    public void show(JSONObject data) {
        grid.show(data);
        belt.show(data.optJSONArray("items"));
        credits.setText("Credits  " + data.optInt("credits"));
        JSONArray list = data.optJSONArray("ammo");
        String state = String.valueOf(list);
        if (state.equals(shownAmmo)) {
            return;
        }
        shownAmmo = state;
        ammo.removeAllViews();
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject type = list.optJSONObject(i);
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            IconView icon = new IconView(getContext());
            icon.show(type.optString("icon"), 42, 37);
            row.addView(icon, new LayoutParams(Ui.px(84), Ui.px(74)));
            TextView text = Ui.text(getContext(), 2, Ui.TEXT);
            text.setText(type.optString("name") + "\n" + type.optInt("count") + " / " + type.optInt("max"));
            text.setPadding(Ui.px(16), 0, 0, 0);
            row.addView(text);
            ammo.addView(row);
        }
    }
}
