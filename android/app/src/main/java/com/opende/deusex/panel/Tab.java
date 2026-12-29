package com.opende.deusex.panel;

import android.view.View;

import org.json.JSONObject;

/** One page of the panel. */
interface Tab {
    View view();

    /** The game's name for the data this page shows. */
    String section();

    void show(JSONObject data);
}
