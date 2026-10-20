package ca.invisibleink;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Initial tablet shell; pen capture and recovery are the next milestone. */
public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.rgb(246, 238, 220));
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        page.setPadding(padding, padding, padding, padding);
        TextView title = new TextView(this);
        title.setText("Invisible Ink");
        title.setTextSize(28);
        title.setTextColor(Color.rgb(57, 46, 37));
        page.addView(title);
        TextView status = new TextView(this);
        status.setText("Pen input preview · handwriting is not saved yet");
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        page.addView(status);
        page.addView(new InkView(this), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }
}
