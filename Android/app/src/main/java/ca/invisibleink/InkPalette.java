package ca.invisibleink;

import android.content.Context;
import android.graphics.Color;

/** Device-wide appearance preference; document and ink data keep their original values. */
final class InkPalette {
    static boolean dark(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getBoolean("dark", false);
    }
    final int desk, paper, text, line, button, selected, selectedText;
    InkPalette(boolean dark) {
        desk = Color.parseColor(dark ? "#20201F" : "#F6EEDC");
        paper = Color.parseColor(dark ? "#292927" : "#FAF5E7");
        text = Color.parseColor(dark ? "#EBE3D2" : "#392E25");
        line = Color.parseColor(dark ? "#464640" : "#E1DAC8");
        button = Color.parseColor(dark ? "#3B3B35" : "#E7DAC3");
        selected = Color.parseColor(dark ? "#C5AC83" : "#614D3D");
        selectedText = Color.parseColor(dark ? "#24231F" : "#FFF9E9");
    }
}
