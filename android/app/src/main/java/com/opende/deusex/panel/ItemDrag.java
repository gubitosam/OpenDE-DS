package com.opende.deusex.panel;

import org.json.JSONArray;
import org.json.JSONObject;

/** One item on its way through the inventory. Lengths are in cells of the grid. */
final class ItemDrag {
    final long id;
    private final float grabX;
    private final float grabY;
    JSONObject item;
    /** The item's upper left corner. */
    float left;
    float top;
    /** Where it would land in the grid, when it is over the grid. */
    int column;
    int row;
    boolean overGrid;
    boolean fits;
    boolean overBelt;

    ItemDrag(JSONObject item, float fingerX, float fingerY) {
        this.item = item;
        id = item.optLong("id");
        grabX = fingerX - item.optInt("x");
        grabY = fingerY - item.optInt("y");
        left = item.optInt("x");
        top = item.optInt("y");
    }

    void moveTo(float fingerX, float fingerY, JSONObject inventory) {
        left = fingerX - grabX;
        top = fingerY - grabY;
        int columns = inventory.optInt("columns", 5);
        int rows = inventory.optInt("rows", 6);
        overGrid = fingerX >= 0 && fingerY >= 0 && fingerX < columns && fingerY < rows;
        // A little over the edge still means the last cell.
        column = Math.max(0, Math.min(Math.round(left), columns - width(item)));
        row = Math.max(0, Math.min(Math.round(top), rows - height(item)));
        fits = overGrid && isFree(inventory.optJSONArray("items"));
    }

    boolean moved() {
        return column != item.optInt("x") || row != item.optInt("y");
    }

    /** Only for the colour under the finger. The game decides again when the item is dropped. */
    private boolean isFree(JSONArray items) {
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject other = items.optJSONObject(i);
            int x = other.optInt("x");
            int y = other.optInt("y");
            if (other.optLong("id") != id && column < x + width(other) && x < column + width(item) && row < y + height(other) && y < row + height(item)) {
                return false;
            }
        }
        return true;
    }

    static int width(JSONObject item) {
        return item.optInt("width", 1);
    }

    static int height(JSONObject item) {
        return item.optInt("height", 1);
    }
}
