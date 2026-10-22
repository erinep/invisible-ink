package ca.invisibleink;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Native tablet writing desk; files and recognition are owned by InkApplication. */
public final class MainActivity extends Activity {
    private InkApplication app;
    private Notebook.Book book;
    private Notebook.Section section;
    private InkView ink;
    private InkView.Listener inkListener;
    private CursorEditor editor;
    private TextView status, heading, dates, settingsStatus;
    private TextView excerpt;
    private InkPalette colors;
    private LinearLayout root;
    private Workspace writingArea;
    private LinearLayout sectionTabs;
    private ScrollView tabScroll;
    private LinearLayout pagesSidebar;
    private boolean pagesVisible=true;
    private View dropMarkerOwner;
    private String mode = "Write";
    private boolean libraryScreen = true, updating, keyboardShown;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastStroke;
    private int capturedAnchor;
    private long capturedStart;
    private android.widget.Switch modeToggle;
    private TextView writeModeLabel, readModeLabel;
    private final List<View> writeControls=new ArrayList<>();
    private LinearLayout adjustmentTray,controlsHost;
    private ControlDock controlDock;
    private Button expandControls;
    private boolean controlsCollapsed;
    private final List<View> secondaryControls=new ArrayList<>();
    private Button settleControl;
    private TextView manualWarning;
    private String adjustment="";
    private float penWidth=1;
    private int penColor;
    private static final int[] INK_COLORS={0,0xff446ab3,0xff269b86,0xffc65350,0xffa06eb6};
    private static final String[] INK_NAMES={"Auto","Blue","Teal","Red","Purple"};
    private final Runnable autosave = () -> app.save();
    private final Runnable autoRecognize = this::tryAutoRecognition;
    private void tryAutoRecognition() {
        if (app.unsaved()) {
            if (app.saveError == null && !isDestroyed()) handler.postDelayed(autoRecognize, 100);
            return;
        }
        if (!isDestroyed() && !libraryScreen && !book.manual && ink != null && !ink.isWriting()
                && !app.recognitionPaused(section) && SystemClock.uptimeMillis() - lastStroke >= 1400) recognize(false);
    }

    @Override public void onCreate(Bundle state) {
        setTheme(InkPalette.dark(this) ? R.style.AppTheme_Dark : R.style.AppTheme);
        colors = new InkPalette(InkPalette.dark(this));
        super.onCreate(state); app = (InkApplication)getApplication();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        controlsCollapsed=getSharedPreferences("control-position",0).getBoolean("collapsed",false);
        if (state != null) { mode = state.getString("mode", "Write"); libraryScreen = state.getBoolean("library", true); pagesVisible=state.getBoolean("pagesVisible",true);controlsCollapsed=state.getBoolean("controlsCollapsed",false); }
        if (!mode.equals("Write") && !mode.equals("Read")) mode = "Write";
        if (app.loadError != null) {
            TextView error = label(app.loadError, 20); error.setPadding(dp(24), dp(24), dp(24), dp(24));
            setContentView(error); return;
        }
        app.listener = this::refresh;
        if (libraryScreen) showLibrary(); else showBook();
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView label(String text, int size) {
        TextView view = new TextView(this); view.setText(text); view.setTextSize(size);
        view.setTextColor(colors.text); return view;
    }
    private Button button(String text, Runnable action) {
        Button button = new Button(this); button.setText(text); button.setAllCaps(false);
        button.setBackgroundTintList(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_selected}, new int[]{}},
                new int[]{colors.selected, colors.button}));
        button.setTextColor(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_selected}, new int[]{}},
                new int[]{colors.selectedText, colors.text}));
        button.setMinHeight(dp(48)); button.setOnClickListener(v -> action.run()); return button;
    }
    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL); return row;
    }
    private void scrollRow(LinearLayout parent, LinearLayout row) {
        HorizontalScrollView scroll = new HorizontalScrollView(this); scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row); parent.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
    }
    private void base() {
        if (ink != null) { ink.finishPartial(); ink.seal(); }
        handler.removeCallbacks(autoRecognize);
        clearDropMarker(null);
        controlDock=null;controlsHost=null;modeToggle = null;expandControls=null;secondaryControls.clear(); settleControl=null;manualWarning=null; adjustmentTray=null; adjustment=""; writeControls.clear(); sectionTabs = null; tabScroll = null;
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.desk); root.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                keyboardShown = insets.isVisible(WindowInsets.Type.ime());
                updateChrome();
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(dp(12) + bars.left, dp(8) + bars.top, dp(12) + bars.right, dp(8) + bars.bottom);
                return WindowInsets.CONSUMED;
            }
            return insets;
        });
        ink = null; editor = null; status = null; heading = null; dates = null;
        excerpt = null;
        setContentView(root);
    }
    private void showLibrary() {
        base(); libraryScreen = true;
        LinearLayout title=row();TextView brand=label("Your notebooks",30);brand.setTypeface(Typeface.SERIF,Typeface.BOLD);
        title.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        title.addView(button(InkPalette.dark(this)?"Light mode":"Dark mode",this::toggleDark));root.addView(title);
        TextView invitation=label("Choose a cover. Find your next sentence.",16);invitation.setPadding(0,dp(8),0,dp(20));root.addView(invitation);
        ScrollView scroll=new ScrollView(this);LinearLayout shelves=new LinearLayout(this);shelves.setOrientation(LinearLayout.VERTICAL);
        int columns=Math.max(1,getResources().getConfiguration().screenWidthDp/200),count=0;LinearLayout shelf=null;
        for(Notebook.Book item:app.library.books)if(!item.trashed) {
            if(count%columns==0){shelf=row();shelves.addView(shelf,new LinearLayout.LayoutParams(-1,-2));}
            Button cover=button(item.title,() -> {app.library.selectedBook=item.id;app.save();showBook();});
            cover.setBackgroundTintList(null);cover.setBackground(new NotebookCover(item));cover.setTextColor(Color.WHITE);
            cover.setTypeface(Typeface.SERIF,Typeface.BOLD);cover.setTextSize(20);cover.setGravity(Gravity.TOP|Gravity.START);
            cover.setPadding(dp(24),dp(24),dp(16),dp(44));cover.setMaxLines(4);cover.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cover.setStateListAnimator(null);cover.setElevation(dp(3));cover.setContentDescription(item.title);
            cover.setOnLongClickListener(v -> {notebookActions(v,item);return true;});
            LinearLayout.LayoutParams card=new LinearLayout.LayoutParams(0,dp(176),1);card.setMargins(dp(8),dp(8),dp(8),dp(18));shelf.addView(cover,card);count++;
        }
        if(shelf!=null)for(int i=count%columns;i>0&&i<columns;i++)shelf.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        if(count==0){TextView empty=label("A fresh notebook is a good place to begin.",22);empty.setTypeface(Typeface.SERIF);shelves.addView(empty);}
        scroll.addView(shelves);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(button("+ New book",this::newBook));
        if(app.library.books.stream().anyMatch(item -> item.trashed))root.addView(button("Notebook trash",this::restoreNotebook));
        TextView tip=label("Hold a cover to rename it or move it to trash.",13);tip.setPadding(dp(8),dp(6),0,dp(6));root.addView(tip);
        status = label("", 14); root.addView(status); refresh();
    }
    private void notebookActions(View anchor,Notebook.Book item) {
        LinearLayout actions=row();actions.setPadding(dp(6),dp(4),dp(6),dp(4));
        android.widget.PopupWindow popup=new android.widget.PopupWindow(actions,dp(104),dp(56),true);
        android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();background.setColor(colors.paper);background.setCornerRadius(dp(10));
        popup.setBackgroundDrawable(background);popup.setElevation(dp(8));popup.setOutsideTouchable(true);
        addTool(actions,"Rename notebook","pen",() -> {popup.dismiss();prompt("Notebook name",item.title,value -> {item.title=value;app.save();showLibrary();});},false);
        addTool(actions,"Delete notebook","delete",() -> {popup.dismiss();new AlertDialog.Builder(this).setTitle("Move notebook to trash?")
            .setMessage("All pages and ink are kept. Restore this notebook from Notebook trash.")
            .setNegativeButton("Cancel",null).setPositiveButton("Move to trash",(d,w) -> {
                item.trashed=true;if(item.id.equals(app.library.selectedBook))app.library.selectedBook="";app.save();showLibrary();
            }).show();},false);
        popup.showAsDropDown(anchor,dp(8),-dp(64));
    }
    private void restoreNotebook() {
        List<Notebook.Book> deleted=new ArrayList<>();for(Notebook.Book item:app.library.books)if(item.trashed)deleted.add(item);
        new AlertDialog.Builder(this).setTitle("Restore a notebook").setItems(deleted.stream().map(item -> item.title).toArray(String[]::new),(d,w) -> {
            deleted.get(w).trashed=false;app.save();showLibrary();
        }).setNegativeButton("Cancel",null).show();
    }
    private final class NotebookCover extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final Notebook.Book notebook;
        private final int tint;
        NotebookCover(Notebook.Book value){notebook=value;int[] palette={0xff526d72,0xff925b50,0xff62608b,0xff54735c,0xff8b7047,0xff4d6688};tint=palette[Math.floorMod(value.id.hashCode(),palette.length)];}
        @Override public void draw(android.graphics.Canvas canvas){
            android.graphics.Rect b=getBounds();paint.setColor(tint);canvas.drawRoundRect(b.left,b.top,b.right,b.bottom,dp(8),dp(8),paint);
            paint.setColor(0x44000000);canvas.drawRect(b.left+dp(12),b.top,b.left+dp(16),b.bottom,paint);
            paint.setColor(0xffe6c994);float x=b.right-dp(30);android.graphics.Path ribbon=new android.graphics.Path();
            ribbon.moveTo(x-dp(7),b.top);ribbon.lineTo(x+dp(7),b.top);ribbon.lineTo(x+dp(7),b.top+dp(34));ribbon.lineTo(x,b.top+dp(28));ribbon.lineTo(x-dp(7),b.top+dp(34));ribbon.close();canvas.drawPath(ribbon,paint);
            paint.setColor(0x99ffffff);paint.setStrokeWidth(dp(1));canvas.drawLine(b.left+dp(32),b.bottom-dp(42),b.right-dp(22),b.bottom-dp(42),paint);
            paint.setTextSize(dp(12));paint.setTypeface(Typeface.DEFAULT);
            long pages=notebook.sections.stream().filter(page -> !page.trashed).count();
            canvas.drawText(notebook.id.equals(app.library.selectedBook)?"CURRENT":pages+(pages==1?" PAGE":" PAGES"),b.left+dp(32),b.bottom-dp(22),paint);
        }
        @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
        @Override public void setColorFilter(android.graphics.ColorFilter filter){paint.setColorFilter(filter);}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
    private void showBook() {
        base(); libraryScreen = false; book = app.library.selected(); section = book.selected();
        LinearLayout screen=root,desk=row();desk.setGravity(Gravity.TOP);
        screen.addView(desk,new LinearLayout.LayoutParams(-1,-1));
        pagesSidebar=new LinearLayout(this);pagesSidebar.setOrientation(LinearLayout.VERTICAL);pagesSidebar.setPadding(0,0,dp(10),0);pagesSidebar.setVisibility(pagesVisible?View.VISIBLE:View.GONE);
        int sidebarWidth=getResources().getConfiguration().screenWidthDp<900?176:208;
        desk.addView(pagesSidebar,new LinearLayout.LayoutParams(dp(sidebarWidth),-1));
        Button back=tabControl("‹ Notebooks",() -> {saveNow();showLibrary();});back.setTextSize(15);back.setContentDescription("Back to notebooks");

        LinearLayout pagesHeader=row();pagesSidebar.addView(pagesHeader,new LinearLayout.LayoutParams(-1,dp(44)));
        TextView pagesTitle=label("Pages",18);pagesTitle.setPadding(dp(6),0,0,0);pagesHeader.addView(pagesTitle,new LinearLayout.LayoutParams(0,-2,1));
        tabScroll=new ScrollView(this);tabScroll.setFillViewport(false);sectionTabs=new LinearLayout(this);sectionTabs.setOrientation(LinearLayout.VERTICAL);
        tabScroll.addView(sectionTabs);pagesSidebar.addView(tabScroll,new LinearLayout.LayoutParams(-1,0,1));
        Button addPage=tabControl("+ Add page",this::addSection);addPage.setTextSize(15);addPage.setContentDescription("New page");
        pagesSidebar.addView(addPage,new LinearLayout.LayoutParams(-1,dp(44)));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);desk.addView(root,new LinearLayout.LayoutParams(0,-1,1));
        heading=label("",20);LinearLayout header=row();
        header.addView(back,new LinearLayout.LayoutParams(dp(128),dp(44)));
        Button showPages=tabControl("☰",() -> {});
        showPages.setContentDescription("Show or hide pages");showPages.setTooltipText("Show or hide pages");
        showPages.setOnClickListener(v -> {
            pagesVisible=!pagesVisible;pagesSidebar.setVisibility(pagesVisible?View.VISIBLE:View.GONE);
            ((android.view.ViewGroup)v.getParent()).removeView(v);
            (pagesVisible?pagesHeader:header).addView(v,0,new LinearLayout.LayoutParams(dp(44),dp(44)));
        });
        (pagesVisible?pagesHeader:header).addView(showPages,0,new LinearLayout.LayoutParams(dp(44),dp(44)));
        View spacer=new View(this);header.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        android.widget.ImageButton theme=new android.widget.ImageButton(this);
        theme.setImageResource(InkPalette.dark(this)?R.drawable.ic_day:R.drawable.ic_night);
        theme.setImageTintList(android.content.res.ColorStateList.valueOf(colors.text));theme.setBackgroundColor(Color.TRANSPARENT);
        theme.setPadding(dp(12),dp(10),dp(12),dp(10));theme.setContentDescription(InkPalette.dark(this)?"Switch to day mode":"Switch to night mode");
        theme.setTooltipText(theme.getContentDescription());theme.setOnClickListener(v -> toggleDark());
        header.addView(theme,new LinearLayout.LayoutParams(dp(48),dp(44)));
        android.widget.ImageButton settings=new android.widget.ImageButton(this);
        settings.setImageResource(R.drawable.ic_settings);settings.setImageTintList(android.content.res.ColorStateList.valueOf(colors.text));
        settings.setBackgroundColor(Color.TRANSPARENT);settings.setPadding(dp(12),dp(10),dp(12),dp(10));
        settings.setContentDescription("Settings and options");settings.setTooltipText("Settings and options");
        settings.setOnClickListener(v -> deskMenu());header.addView(settings,new LinearLayout.LayoutParams(dp(48),dp(44)));
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));fillSectionTabs(true);
        controlDock=new ControlDock(this,controlsCollapsed,colors,new ControlDock.Listener(){
            public void beforeMove(){ink.finishPartial();ink.seal();closeAdjustment();}
            public void collapse(boolean value){setControlsCollapsed(value);}
        });
        root.addView(controlDock,new LinearLayout.LayoutParams(-1,0,1));root=controlDock.page;
        excerpt = label("", 16); excerpt.setPadding(dp(12), dp(8), dp(12), dp(8));
        excerpt.setLines(3); excerpt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        excerpt.setBackgroundColor(colors.paper); root.addView(excerpt);
        writingArea = new Workspace();
        root.addView(writingArea, new LinearLayout.LayoutParams(-1, 0, 1));
        dates = label("", 12); dates.setPadding(dp(12), 0, dp(12), 0);
        writingArea.addView(dates);
        updating = true;
        editor = new CursorEditor(); editor.setTextSize(20); editor.setTypeface(Typeface.SERIF);
        editor.setGravity(Gravity.TOP | Gravity.START); editor.setPadding(dp(32), dp(24), dp(32), dp(24));
        editor.setLineSpacing(0,2f);
        editor.setBackgroundColor(colors.paper); editor.setTextColor(colors.text);
        editor.setHintTextColor(colors.text);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setText(section.text); editor.setSelection(Math.min(section.caret, section.text.length()));
        updating = false;
        if (android.os.Build.VERSION.SDK_INT >= 34) editor.setAutoHandwritingEnabled(false);
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (updating) return;
                Notebook.Section beforeEdit = section.copy();
                String inserted = s.subSequence(start, start + count).toString();
                if (inserted.equals("\n")) section.paragraph(start, before, System.currentTimeMillis());
                else section.replace(start, before, inserted, System.currentTimeMillis());
                app.record(beforeEdit, section, inserted.equals("\n") ? "Paragraph" : "Typing",
                        !inserted.equals("\n") && count <= 1 && before <= 1);
                updateExcerpt();
                if (ink != null) ink.seal();
                handler.removeCallbacks(autosave); handler.postDelayed(autosave, 400);
            }
            @Override public void afterTextChanged(Editable s) { if(!updating) { renderStyles();  } }
        });
        writingArea.addView(editor);
        ink = new InkView(this); writingArea.addView(ink);
        inkListener = new InkView.Listener() {
            public String begin() {
                handler.removeCallbacks(autoRecognize);
                capturedAnchor = editor.getSelectionStart() < 0 ? section.caret : editor.getSelectionStart();
                capturedStart = System.currentTimeMillis();
                return Notebook.id();
            }
            public void completed(String id, Notebook.Stroke stroke) {
                Notebook.Section beforeEdit = section.copy();
                Notebook.Group group = section.findGroup(id);
                if (group == null) {
                    group = new Notebook.Group(); group.id = id; group.anchor = capturedAnchor;
                    group.started = capturedStart; section.pending.add(group);
                }
                group.strokes.add(stroke); group.ended = System.currentTimeMillis();
                section.caret = Math.max(0, editor.getSelectionStart());
                app.record(beforeEdit, section, "Handwriting", false);
                app.resumeRecognition(section);
                lastStroke = SystemClock.uptimeMillis(); app.save();
                handler.removeCallbacks(autoRecognize);
                if (!book.manual) handler.postDelayed(autoRecognize, Math.max(1500, book.idleMillis));
            }
            public void settled() { /* Recognition has its own minimum pause for whole words. */ }
            public void eraser() { eraseLast(); }
            public void history(boolean redo) { undo(redo); }
            public boolean canFade() { return !app.unsaved() && app.saveError == null; }
        };
        penWidth=getSharedPreferences("pen",0).getFloat("width",1);
        penColor=getSharedPreferences("pen",0).getInt("color",0);
        ink.appearance(penWidth,penColor);
        ink.bind(section, inkListener);
        ink.timing(book.idleMillis, book.fadeMillis, book.manual);
        if (app.recognitionPaused(section)) ink.reloadPending();
        LinearLayout controls = row();
        Button grip=tabControl("≡",() -> android.widget.Toast.makeText(this,"Drag this grip to move controls; drop at the bottom to dock",android.widget.Toast.LENGTH_SHORT).show());
        grip.setContentDescription("Move controls");grip.setTooltipText("Drag controls · release near bottom to dock");controls.addView(grip,new LinearLayout.LayoutParams(dp(32),dp(48)));
        controlDock.bindGrip(grip);
        LinearLayout modeControl=row(); modeControl.setPadding(dp(8),0,dp(12),0);
        writeModeLabel=label("Freehand",16);readModeLabel=label("Type",16);
        modeToggle = new android.widget.Switch(this); modeToggle.setShowText(false);
        modeToggle.setMinHeight(dp(48)); modeToggle.setPadding(dp(10),0,dp(10),0);
        modeToggle.setContentDescription("Freehand / Type mode"); modeToggle.setChecked(mode.equals("Read"));
        modeToggle.setThumbTintList(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{colors.selected,colors.text}));
        modeToggle.setOnCheckedChangeListener((v,checked) -> { mode=checked?"Read":"Write";applyMode(); });
        writeModeLabel.setOnClickListener(v -> modeToggle.setChecked(false));
        readModeLabel.setOnClickListener(v -> modeToggle.setChecked(true));
        modeControl.addView(writeModeLabel);modeControl.addView(modeToggle);modeControl.addView(readModeLabel);controls.addView(modeControl);
        controls.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        settleControl=addTool(controls,"Settle ink","settle",() -> recognize(true),true);
        secondaryControls.add(addTool(controls,"Undo","undo",() -> undo(false),false));
        secondaryControls.add(addTool(controls,"Redo","redo",() -> undo(true),false));
        secondaryControls.add(addTool(controls,"+ Paragraph","paragraph",this::newParagraph,true));
        secondaryControls.add(addTool(controls,"Timing","time",() -> showAdjustment("Timing"),true));
        secondaryControls.add(addTool(controls,"Pen options","pen",() -> showAdjustment("Pen"),true));
        expandControls=tabControl("",() -> setControlsCollapsed(!controlsCollapsed));expandControls.setContentDescription("Collapse controls");expandControls.setTooltipText("Collapse controls");
        controls.addView(expandControls,new LinearLayout.LayoutParams(dp(48),dp(48)));
        controls.setPadding(dp(4),0,dp(4),0);
        android.graphics.drawable.GradientDrawable bar=new android.graphics.drawable.GradientDrawable();
        bar.setColor(colors.button);bar.setCornerRadius(dp(18));controls.setBackground(bar);
        adjustmentTray=new LinearLayout(this);adjustmentTray.setOrientation(LinearLayout.VERTICAL);
        adjustmentTray.setPadding(dp(12),dp(4),dp(12),dp(4));adjustmentTray.setBackgroundColor(colors.button);
        controlsHost=new LinearLayout(this);controlsHost.setOrientation(LinearLayout.VERTICAL);
        adjustmentTray.setVisibility(View.GONE);controlsHost.addView(adjustmentTray,new LinearLayout.LayoutParams(-1,-2));
        manualWarning=label("Auto settle disabled · Tap Settle ink when ready",12);
        manualWarning.setPadding(dp(8),dp(4),dp(8),dp(4));controlsHost.addView(manualWarning);
        controlsHost.addView(controls,new LinearLayout.LayoutParams(-1,dp(52)));controlDock.install(controlsHost);
        status=label("",12);status.setPadding(dp(8),dp(4),dp(8),0);root.addView(status);
        applyMode(); refresh();
    }
    private void applyMode() {
        if (ink == null) return;
        if (modeToggle != null) {
            modeToggle.setChecked(mode.equals("Read"));
            writeModeLabel.setTypeface(Typeface.DEFAULT,mode.equals("Write")?Typeface.BOLD:Typeface.NORMAL);
            readModeLabel.setTypeface(Typeface.DEFAULT,mode.equals("Read")?Typeface.BOLD:Typeface.NORMAL);
        }
        for(View control:writeControls)control.setVisibility(mode.equals("Write")?View.VISIBLE:View.GONE);
        if(mode.equals("Read"))closeAdjustment();
        updateManualControls();updateControlBar();
        ink.finishPartial(); ink.seal();
        editor.setVisibility(mode.equals("Write") ? View.GONE : View.VISIBLE);
        updateChrome();
        ink.setVisibility(mode.equals("Read") ? View.GONE : View.VISIBLE);
        excerpt.setVisibility(mode.equals("Write") ? View.VISIBLE : View.GONE);
        updateExcerpt();
        if (mode.equals("Write")) {
            editor.clearFocus();
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(editor.getWindowToken(), 0);
        }
        renderStyles();
        writingArea.requestLayout();
    }
    private void setControlsCollapsed(boolean collapsed) {
        ink.finishPartial();ink.seal();controlsCollapsed=collapsed;if(collapsed)closeAdjustment();updateControlBar();
    }
    private void updateControlBar() {
        if(expandControls==null)return;
        android.graphics.drawable.Drawable chevron=getDrawable(R.drawable.ic_chevron_down).mutate();
        chevron.setTint(colors.text);chevron.setBounds(0,0,dp(24),dp(24));
        expandControls.setCompoundDrawables(chevron,null,null,null);expandControls.setPadding(dp(12),dp(12),dp(12),dp(12));
        expandControls.setContentDescription("Collapse controls");
        expandControls.setTooltipText(expandControls.getContentDescription());
        for(View control:secondaryControls)control.setVisibility(writeControls.contains(control)&&!mode.equals("Write")?View.GONE:View.VISIBLE);
        if(controlDock!=null)controlDock.setCollapsed(controlsCollapsed);
        if(status!=null)status.setVisibility(app.saveError==null?View.GONE:View.VISIBLE);
    }
    private Button addTool(LinearLayout row,String name,String icon,Runnable action,boolean writeOnly) {
        Button control=button("",action);control.setContentDescription(name);control.setTooltipText(name.equals("+ Paragraph")?"New paragraph":name);
        control.setMinWidth(0);control.setMinimumWidth(0);control.setPadding(dp(10),dp(12),dp(10),dp(12));
        control.setBackgroundColor(Color.TRANSPARENT);control.setStateListAnimator(null);control.setElevation(0);
        android.graphics.drawable.Drawable drawable=getDrawable(getResources().getIdentifier("ic_"+icon,"drawable",getPackageName())).mutate();
        drawable.setTint(colors.text);drawable.setBounds(0,0,dp(24),dp(24));control.setCompoundDrawables(drawable,null,null,null);
        row.addView(control,new LinearLayout.LayoutParams(dp(44),dp(48)));if(writeOnly)writeControls.add(control);return control;
    }
    private void closeAdjustment() {
        adjustment="";if(adjustmentTray!=null)adjustmentTray.setVisibility(View.GONE);
    }
    private void showAdjustment(String kind) {
        ink.finishPartial();ink.seal();
        if(adjustment.equals(kind)){closeAdjustment();return;}
        adjustment=kind;adjustmentTray.removeAllViews();adjustmentTray.setVisibility(View.VISIBLE);
        LinearLayout title=row();TextView heading=label(kind.equals("Timing")?"Ink timing":"Pen",16);
        title.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button close=tabControl("×",this::closeAdjustment);close.setContentDescription("Close writing controls");
        title.addView(close,new LinearLayout.LayoutParams(dp(44),dp(40)));adjustmentTray.addView(title);
        if(kind.equals("Timing")) {
            CheckBox manual=new CheckBox(this);manual.setText("Manual settle");manual.setTextColor(colors.text);manual.setChecked(book.manual);
            manual.setOnCheckedChangeListener((v,checked) -> setManual(checked));adjustmentTray.addView(manual);
            CheckBox preview=new CheckBox(this);preview.setText("Show Freehand preview");preview.setTextColor(colors.text);
            preview.setChecked(getSharedPreferences("writing",0).getBoolean("preview",true));
            preview.setOnCheckedChangeListener((v,checked) -> {getSharedPreferences("writing",0).edit().putBoolean("preview",checked).apply();updateExcerpt();});
            adjustmentTray.addView(preview);
            inlineTimer("Idle delay",true);inlineTimer("Fade duration",false);
        } else {
            LinearLayout widths=row();String[] names={"Thin","Medium","Thick"};float[] values={.55f,1,1.65f};
            for(int i=0;i<names.length;i++) {
                final float value=values[i];Button choice=button(names[i],() -> {
                    ink.appearance(value,penColor);penWidth=value;getSharedPreferences("pen",0).edit().putFloat("width",value).apply();
                    for(int j=0;j<widths.getChildCount();j++)widths.getChildAt(j).setSelected(j==(value<.8f?0:value>1.3f?2:1));
                });choice.setSelected(Math.abs(penWidth-value)<.01f);widths.addView(choice,new LinearLayout.LayoutParams(0,dp(44),1));
            }
            adjustmentTray.addView(widths);
            LinearLayout swatches=row();
            for(int i=0;i<INK_COLORS.length;i++) {
                final int value=INK_COLORS[i];Button choice=button("●",() -> {
                    ink.appearance(penWidth,value);penColor=value;getSharedPreferences("pen",0).edit().putInt("color",value).apply();
                    for(int j=0;j<swatches.getChildCount();j++)swatches.getChildAt(j).setSelected(INK_COLORS[j]==value);
                });choice.setTextSize(24);choice.setTextColor(value==0?colors.text:value);
                choice.setContentDescription(INK_NAMES[i]);choice.setTooltipText(INK_NAMES[i]);choice.setSelected(penColor==value);
                choice.setMinWidth(0);choice.setMinimumWidth(0);swatches.addView(choice,new LinearLayout.LayoutParams(0,dp(44),1));
            }
            adjustmentTray.addView(swatches);
        }
    }
    private void updateManualControls() {
        boolean manual=book!=null&&book.manual&&mode.equals("Write");
        if(settleControl!=null)settleControl.setVisibility(manual?View.VISIBLE:View.GONE);
        if(manualWarning!=null)manualWarning.setVisibility(manual?View.VISIBLE:View.GONE);
    }
    private void setManual(boolean checked) {
        ink.finishPartial();ink.seal();book.manual=checked;
        ink.timing(book.idleMillis,book.fadeMillis,checked);handler.removeCallbacks(autoRecognize);
        if(!checked&&!app.recognitionPaused(section)&&!section.pending.isEmpty())
            handler.postDelayed(autoRecognize,Math.max(1500,book.idleMillis));
        updateManualControls();app.save();
    }
    private void inlineTimer(String name,boolean idle) {
        LinearLayout line=row();TextView value=label("",14);value.setMinWidth(dp(132));line.addView(value);
        SeekBar slider=new SeekBar(this);slider.setContentDescription(name);slider.setMax(50);
        slider.setProgress((int)((idle?book.idleMillis:book.fadeMillis)/100));
        value.setText(String.format(Locale.CANADA,"%s  %.1fs",name,slider.getProgress()/10.0));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){
                value.setText(String.format(Locale.CANADA,"%s  %.1fs",name,progress/10.0));
                if(user){if(idle)book.idleMillis=progress*100L;else book.fadeMillis=progress*100L;
                    ink.timing(book.idleMillis,book.fadeMillis,book.manual);app.save();}
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){
                if(idle)book.idleMillis=bar.getProgress()*100L;else book.fadeMillis=bar.getProgress()*100L;
                ink.timing(book.idleMillis,book.fadeMillis,book.manual);app.save();
            }
        });
        line.addView(slider,new LinearLayout.LayoutParams(0,dp(44),1));adjustmentTray.addView(line);
    }
    private static final class InkStyleSpan extends android.text.style.StyleSpan { InkStyleSpan(int style){super(style);} }
    private static final class InkUnderlineSpan extends android.text.style.UnderlineSpan { }
    private void renderStyles() {
        if(editor==null || section==null)return;
        Editable text=editor.getText();
        for(InkStyleSpan span:text.getSpans(0,text.length(),InkStyleSpan.class))text.removeSpan(span);
        for(InkUnderlineSpan span:text.getSpans(0,text.length(),InkUnderlineSpan.class))text.removeSpan(span);
        for(TextFormatting.Run run:section.styles) {
            if(run.start<0 || run.start+run.length>text.length())continue;
            int type=((run.bits&1)!=0?Typeface.BOLD:0)|((run.bits&2)!=0?Typeface.ITALIC:0);
            if(type!=0)text.setSpan(new InkStyleSpan(type),run.start,run.start+run.length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if((run.bits&4)!=0)text.setSpan(new InkUnderlineSpan(),run.start,run.start+run.length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    private void updateChrome() {
        if (heading != null) heading.setVisibility(keyboardShown ? View.GONE : View.VISIBLE);
        if (dates != null) dates.setVisibility(View.GONE);
    }
    private void refresh() {
        if (isDestroyed() || status == null) return;
        status.setText(app.saveError==null?"":"Writing could not be saved. Open Settings to retry.");
        status.setVisibility(app.saveError==null?View.GONE:View.VISIBLE);
        if(settingsStatus!=null)settingsStatus.setText(statusDetails());
        updateControlBar();
        if (libraryScreen || editor == null) return;
        heading.setText(section.title.isEmpty() ? "Untitled page" : section.title);
        if (sectionTabs != null) for (int i = 0; i < sectionTabs.getChildCount(); i++) {
            View child = sectionTabs.getChildAt(i);
            if (child.getTag() instanceof Notebook.Section) {
                Notebook.Section item = (Notebook.Section)child.getTag();
                String title = item.title.isEmpty() ? "Untitled page" : item.title;
                child.setSelected(item == section);
                ((Button)child).setText(title); child.setContentDescription("Page: " + title);
            }
        }
        if (!editor.getText().toString().equals(section.text)) {
            updating = true; editor.setText(section.text);
            editor.setSelection(Math.min(section.caret, section.text.length())); updating = false;
        }
        ink.syncPending(); renderStyles();  updateExcerpt();
    }
    private void updateExcerpt() {
        if (excerpt != null && section != null) {
            String preview=TextExcerpt.around(section.text,section.caret);
            boolean visible=mode.equals("Write")&&getSharedPreferences("writing",0).getBoolean("preview",true);
            excerpt.setVisibility(visible?View.VISIBLE:View.GONE);
            if(!preview.contentEquals(excerpt.getText()))excerpt.setText(preview);
        }
    }
    private void newParagraph() {
        ink.finishPartial(); ink.seal();
        int start = Math.max(0, Math.min(editor.getSelectionStart(), editor.getSelectionEnd()));
        int end = Math.max(start, Math.max(editor.getSelectionStart(), editor.getSelectionEnd()));
        handler.removeCallbacks(autosave);
        Notebook.Section beforeEdit = section.copy();
        section.paragraph(start, end - start, System.currentTimeMillis());
        app.record(beforeEdit, section, "Paragraph", false);
        refresh(); app.save();
        int number = TextExcerpt.paragraphNumber(section.text, section.caret);
        String message = getString(R.string.paragraph_started, number);
        excerpt.announceForAccessibility(message);
        excerpt.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
    }
    private void toggleDark() {
        saveNow();
        getSharedPreferences("appearance", MODE_PRIVATE).edit().putBoolean("dark", !InkPalette.dark(this)).apply();
        recreate();
    }
    private void recognize(boolean explicit) {
        if (ink == null || ink.isWriting()) return;
        ink.seal();
        if (!app.ready) { if (explicit) settings(); return; }
        if (explicit) app.resumeRecognition(section);
        if (app.recognitionPaused(section)) return;
        Notebook.Section destination = section;
        long inputAtRequest = lastStroke;
        app.recognize(destination, () -> {
            if (!isDestroyed() && !libraryScreen && ink != null && !destination.pending.isEmpty()
                    && destination == section && !ink.isWriting() && inputAtRequest == lastStroke
                    && (explicit || !book.manual)) recognize(explicit);
        });
    }
    private void undo(boolean redo) {
        ink.finishPartial(); ink.seal();
        handler.removeCallbacks(autoRecognize); handler.removeCallbacks(autosave);
        String label = app.undo(section, redo);
        ink.reloadPending(); refresh();
        updating = true; editor.setSelection(Math.min(section.caret, section.text.length())); updating = false;
        android.widget.Toast.makeText(this, label.isEmpty() ? "Nothing to " + (redo ? "redo" : "undo")
                : (redo ? "Redid " : "Undid ") + label.toLowerCase(Locale.CANADA), android.widget.Toast.LENGTH_SHORT).show();
    }
    private void eraseLast() {
        if (app.recognizing) return;
        ink.finishPartial(); ink.seal();
        if (section.pending.isEmpty()) return;
        Notebook.Section beforeEdit = section.copy();
        Notebook.Group group = section.pending.get(section.pending.size() - 1);
        group.strokes.remove(group.strokes.size() - 1);
        if (group.strokes.isEmpty()) section.pending.remove(group);
        app.record(beforeEdit, section, "Erase stroke", false);
        app.save(); showBook();
    }
    private void prompt(String title, String initial, java.util.function.Consumer<String> action) {
        prompt(title, initial, action, false);
    }
    private void prompt(String title, String initial, java.util.function.Consumer<String> action, boolean allowEmpty) {
        EditText input = new EditText(this); input.setSingleLine(true); input.setText(initial);
        input.setSelectAllOnFocus(true);
        input.setContentDescription("Name");
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(input).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!allowEmpty && value.isEmpty()) { input.setError("Enter a name"); return; }
            dialog.dismiss(); action.accept(value);
        });
    }
    private void renameSection(Notebook.Section target, Runnable after) {
        prompt("Rename page", target.title, value -> {
            target.title = value; app.save(); refresh(); if (after != null) after.run();
        }, true);
    }
    private void newBook() {
        LinearLayout form = new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(8), dp(24), dp(8));
        EditText title = new EditText(this); title.setSingleLine(true); title.setHint("Book name");
        title.setContentDescription("Book name"); form.addView(title);
        EditText first = new EditText(this); first.setSingleLine(true); first.setHint("First page name (optional)");
        first.setContentDescription("First page name (optional)"); form.addView(first);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("New book").setView(form)
                .setNegativeButton("Cancel", null).setPositiveButton("Create book", null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = title.getText().toString().trim();
            if (name.isEmpty()) { title.setError("Give your book a name"); title.requestFocus(); return; }
            Notebook.Book added = new Notebook.Book(); added.title = name;
            Notebook.Section opening = added.selected(); opening.title = first.getText().toString().trim();
            if (opening.title.isEmpty()) opening.title = "First page";
            app.library.books.add(added); app.library.selectedBook = added.id;
            dialog.dismiss(); mode = "Write"; app.save(); showBook();
        }));
        dialog.show();
    }
    private void switchSection(Notebook.Section next) {
        if (next == section) return;
        closeAdjustment();saveNow(); handler.removeCallbacks(autoRecognize);
        section = next; book.selectedSection = next.id;
        updating = true; editor.setText(next.text); editor.setSelection(Math.min(next.caret,next.text.length())); updating = false;
        ink.bind(next,inkListener); ink.timing(book.idleMillis,book.fadeMillis,book.manual);
        if (app.recognitionPaused(next)) ink.reloadPending();
        refresh(); app.save();
    }
    private void deskMenu() {
        new AlertDialog.Builder(this).setTitle(book.title)
                .setItems(new String[]{"Library","New page","Manage pages","Writing settings","Rename book",controlsCollapsed?"Show controls":"Hide controls","Dock controls at bottom"}, (d,i) -> {
                    if (i==0) { saveNow(); showLibrary(); }
                    else if(i==1) addSection();
                    else if(i==2) manageSections();
                    else if(i==3) settings();
                    else if(i==4)prompt("Book name",book.title,value -> {book.title=value;app.save();});
                    else if(i==5)setControlsCollapsed(!controlsCollapsed);
                    else {controlDock.dock();setControlsCollapsed(false);}
                }).show();
    }
    private void addSection() {
        saveNow(); prompt("New page", "", name -> {
            Notebook.Section added = new Notebook.Section(); added.title = name; book.sections.add(added);
            book.selectedSection = added.id; app.save(); showBook();
        });
    }
    private void fillSectionTabs(boolean revealSelected) {
        if (sectionTabs == null) return;
        clearDropMarker(null); sectionTabs.removeAllViews();
        for (Notebook.Section item : book.sections) if (!item.trashed) {
            String title = item.title.isEmpty() ? "Untitled page" : item.title;
            Button tab = button(title, () -> {
                switchSection(item);
            });
            tab.setTextSize(15); tab.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            tab.setMinWidth(0); tab.setMinimumWidth(0); tab.setMinHeight(dp(44)); tab.setMinimumHeight(dp(44));
            tab.setPadding(dp(10),dp(6),dp(12),dp(6));
            android.graphics.drawable.Drawable grip=getDrawable(R.drawable.ic_page_grip);grip.setTint(colors.text);
            tab.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            tab.setCompoundDrawablesWithIntrinsicBounds(grip,null,null,null);tab.setCompoundDrawablePadding(dp(8)); tab.setStateListAnimator(null); tab.setElevation(0);
            android.graphics.drawable.GradientDrawable active = new android.graphics.drawable.GradientDrawable();
            active.setColor(colors.paper); active.setCornerRadius(dp(8));
            active.setStroke(dp(1),colors.line);
            android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
            background.addState(new int[]{android.R.attr.state_selected}, active);
            background.addState(new int[]{},new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            tab.setBackgroundTintList(null); tab.setBackground(background);
            tab.setTextColor(colors.text);
            final float[] down = new float[2]; final boolean[] dragging = {false},fromGrip={false};
            tab.setOnTouchListener((v,event) -> {
                switch(event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        down[0]=event.getX(); down[1]=event.getY(); dragging[0]=false;
                        fromGrip[0]=true;
                        v.getParent().requestDisallowInterceptTouchEvent(fromGrip[0]); return false;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (fromGrip[0] && !dragging[0] && Math.abs(event.getY()-down[1]) > Math.max(dp(4),android.view.ViewConfiguration.get(this).getScaledTouchSlop()/2)) {
                            v.cancelLongPress();clearDropMarker(null); dragging[0]=v.startDragAndDrop(android.content.ClipData.newPlainText("Section",item.id),
                                    tabShadow(v),item.id,0);
                            v.setPressed(false); return dragging[0];
                        }
                        return dragging[0];
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        v.getParent().requestDisallowInterceptTouchEvent(false); return dragging[0];
                    default: return false;
                }
            });
            tab.setTag(item); tab.setSelected(item == section); tab.setMaxWidth(Integer.MAX_VALUE); tab.setMaxLines(2);
            tab.setEllipsize(android.text.TextUtils.TruncateAt.END); tab.setContentDescription("Page: " + title);
            tab.setOnLongClickListener(v -> {
                fromGrip[0]=false;v.setPressed(false);showPageActions(v,item);return true;
            });
            tab.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(R.id.section_move_earlier,"Move earlier"));
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(R.id.section_move_later,"Move later"));
                }
                @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                    if (action == R.id.section_move_earlier || action == R.id.section_move_later) {
                        saveNow();
                        if (book.moveSection(item.id, action == R.id.section_move_earlier ? -1 : 1)) {
                            app.save(); fillSectionTabs(false);
                        }
                        return true;
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            });
            TabDropMarker marker = new TabDropMarker();
            tab.setOnDragListener((v, event) -> {
                Object source = event.getLocalState();
                if (!(source instanceof String) || book.sections.stream().noneMatch(s -> !s.trashed && s.id.equals(source))) return false;
                switch (event.getAction()) {
                    case android.view.DragEvent.ACTION_DRAG_STARTED: clearDropMarker(null); return true;
                    case android.view.DragEvent.ACTION_DRAG_ENTERED:
                    case android.view.DragEvent.ACTION_DRAG_LOCATION:
                        marker.after = event.getY() >= tab.getHeight()/2f;
                        if (dropMarkerOwner != tab) { clearDropMarker(null); dropMarkerOwner = tab; }
                        tab.setForeground(marker); marker.invalidateSelf();
                        float y=tab.getTop()-tabScroll.getScrollY()+event.getY();
                        if(y<dp(48))tabScroll.smoothScrollBy(0,-dp(24));
                        else if(y>tabScroll.getHeight()-dp(48))tabScroll.smoothScrollBy(0,dp(24));
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_EXITED: clearDropMarker(tab); return true;
                    case android.view.DragEvent.ACTION_DRAG_ENDED: clearDropMarker(null); return true;
                    case android.view.DragEvent.ACTION_DROP:
                        clearDropMarker(null);
                        if (book.dropSection((String)source, item.id, event.getY() >= tab.getHeight()/2f)) {
                            app.save(); sectionTabs.post(() -> { if (!isDestroyed() && sectionTabs != null) fillSectionTabs(false); });
                            tab.announceForAccessibility("Section moved");
                        }
                        return true;
                    default: return false;
                }
            });
            sectionTabs.addView(tab,new LinearLayout.LayoutParams(-1,-2));
            if (revealSelected && item == section) tab.post(() -> {
                if (tabScroll != null && tab.getParent() == sectionTabs) tabScroll.smoothScrollTo(0,Math.max(0,tab.getTop()-dp(24)));
            });
        }
    }
    private void showPageActions(View anchor,Notebook.Section page) {
        LinearLayout actions=row();actions.setPadding(dp(6),dp(4),dp(6),dp(4));
        android.widget.PopupWindow popup=new android.widget.PopupWindow(actions,dp(104),dp(56),true);
        android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
        background.setColor(colors.paper);background.setCornerRadius(dp(10));background.setStroke(dp(1),colors.line);
        popup.setBackgroundDrawable(background);popup.setElevation(dp(8));popup.setOutsideTouchable(true);
        addTool(actions,"Rename page","pen",() -> {popup.dismiss();saveNow();renameSection(page,() -> fillSectionTabs(true));},false);
        addTool(actions,"Delete page","delete",() -> {
            popup.dismiss();saveNow();page.trashed=true;
            if(page.id.equals(book.selectedSection)){book.selectedSection="";book.selectedSection=book.selected().id;}
            app.save();showBook();android.widget.Toast.makeText(this,"Page moved to trash",android.widget.Toast.LENGTH_SHORT).show();
        },false);
        popup.showAsDropDown(anchor,dp(8),0);
    }
    private Button tabControl(String text, Runnable action) {
        Button control=button(text,action); control.setTextSize(22); control.setTypeface(Typeface.DEFAULT);
        control.setMinWidth(0); control.setMinimumWidth(0); control.setMinHeight(dp(44)); control.setMinimumHeight(dp(44));
        control.setPadding(0,0,0,0); control.setElevation(0); control.setStateListAnimator(null);
        control.setBackgroundTintList(null); control.setBackgroundColor(Color.TRANSPARENT); return control;
    }
    private void clearDropMarker(View owner) {
        if (dropMarkerOwner != null && (owner == null || owner == dropMarkerOwner)) {
            dropMarkerOwner.setForeground(null); dropMarkerOwner = null;
        }
    }
    private View.DragShadowBuilder tabShadow(View source) {
        return new View.DragShadowBuilder(source) {
            @Override public void onDrawShadow(android.graphics.Canvas canvas) {
                android.graphics.drawable.Drawable foreground = source.getForeground();
                source.setForeground(null);
                try { super.onDrawShadow(canvas); }
                finally { source.setForeground(foreground); }
            }
        };
    }
    /** Foreground feedback changes no tab geometry while the pointer moves. */
    private final class TabDropMarker extends android.graphics.drawable.Drawable {
        boolean after;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        TabDropMarker() { paint.setColor(colors.selected); }
        @Override public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            float height=dp(3),y=after?bounds.bottom-height:bounds.top;
            canvas.drawRoundRect(bounds.left+dp(4),y,bounds.right-dp(4),y+height,dp(1.5f),dp(1.5f),paint);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
    private void manageSections() {
        saveNow();
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); scroll.addView(list);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Sections · " + book.title).setView(scroll)
                .setPositiveButton("Done", null)
                .setNeutralButton("+ Page", (d, which) -> addSection())
                .setNegativeButton("Restore", (d, which) -> restoreSection()).create();
        fillSections(list, dialog); dialog.show();
    }
    private void fillSections(LinearLayout list, AlertDialog dialog) {
        fillSectionTabs(false);
        list.removeAllViews();
        List<Notebook.Section> active = new ArrayList<>();
        for (Notebook.Section item : book.sections) if (!item.trashed) active.add(item);
        for (int i = 0; i < active.size(); i++) {
            Notebook.Section item = active.get(i); LinearLayout line = row();
            Button open = button((i + 1) + ". " + (item.title.isEmpty() ? "Untitled page" : item.title), () -> {
                book.selectedSection = item.id; app.save(); dialog.dismiss(); showBook();
            });
            open.setSelected(item.id.equals(book.selectedSection));
            open.setMaxLines(2); open.setEllipsize(android.text.TextUtils.TruncateAt.END);
            Button grip = button("≡", () -> android.widget.Toast.makeText(this,
                    "Hold the handle, then drag to a new position", android.widget.Toast.LENGTH_SHORT).show());
            grip.setContentDescription("Hold and drag to reorder " + (item.title.isEmpty() ? "Untitled page" : item.title));
            View.OnLongClickListener beginDrag = v -> v.startDragAndDrop(
                    android.content.ClipData.newPlainText("Section", item.id), new View.DragShadowBuilder(line), item.id, 0);
            grip.setOnLongClickListener(beginDrag); open.setOnLongClickListener(beginDrag);
            grip.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(R.id.section_move_earlier,"Move earlier"));
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(R.id.section_move_later,"Move later"));
                }
                @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                    if (action == R.id.section_move_earlier || action == R.id.section_move_later) {
                        if (book.moveSection(item.id, action == R.id.section_move_earlier ? -1 : 1)) {
                            app.save(); fillSections(list, dialog);
                        }
                        return true;
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            });
            line.setOnDragListener((v, event) -> {
                Object source = event.getLocalState();
                if (!(source instanceof String) || book.sections.stream().noneMatch(s -> !s.trashed && s.id.equals(source))) return false;
                switch (event.getAction()) {
                    case android.view.DragEvent.ACTION_DRAG_STARTED: return true;
                    case android.view.DragEvent.ACTION_DRAG_ENTERED:
                    case android.view.DragEvent.ACTION_DRAG_LOCATION:
                        line.setBackgroundColor(colors.selected);
                        if (list.getParent() instanceof ScrollView) {
                            ScrollView scroll = (ScrollView)list.getParent();
                            int[] rowLocation = new int[2], scrollLocation = new int[2];
                            line.getLocationOnScreen(rowLocation); scroll.getLocationOnScreen(scrollLocation);
                            float y = rowLocation[1] + event.getY() - scrollLocation[1];
                            if (y < dp(48)) scroll.smoothScrollBy(0, -dp(24));
                            else if (y > scroll.getHeight() - dp(48)) scroll.smoothScrollBy(0, dp(24));
                        }
                        return true;
                    case android.view.DragEvent.ACTION_DRAG_EXITED:
                    case android.view.DragEvent.ACTION_DRAG_ENDED:
                        line.setBackgroundColor(Color.TRANSPARENT); return true;
                    case android.view.DragEvent.ACTION_DROP:
                        line.setBackgroundColor(Color.TRANSPARENT);
                        if (book.dropSection((String)source, item.id, event.getY() >= line.getHeight() / 2f)) {
                            app.save();
                            // Rebuild after this dispatch, keeping native drag cleanup on the existing rows.
                            list.post(() -> { if (dialog.isShowing()) fillSections(list, dialog); });
                            list.announceForAccessibility("Section moved");
                        }
                        return true;
                    default: return false;
                }
            });
            line.addView(grip);
            line.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
            Button more = button("⋮", () -> {
                List<String> actions = new ArrayList<>(); actions.add("Rename");
                if (active.size() > 1) actions.add("Move to trash");
                new AlertDialog.Builder(this).setTitle(item.title.isEmpty() ? "Untitled page" : item.title)
                        .setItems(actions.toArray(new String[0]), (d, which) -> {
                            String action = actions.get(which);
                            if (action.equals("Rename")) renameSection(item, () -> fillSections(list, dialog));
                            else if (action.equals("Move to trash")) {
                                new AlertDialog.Builder(this).setTitle("Move section to trash?")
                                        .setMessage("Your writing is kept and can be restored from Sections.")
                                        .setNegativeButton("Cancel", null).setPositiveButton("Move to trash", (confirm, choice) -> {
                                            item.trashed = true;
                                            if (item.id.equals(book.selectedSection)) { book.selectedSection = ""; book.selected(); }
                                            app.save(); dialog.dismiss(); showBook();
                                        }).show();
                            }
                        }).show();
            });
            more.setContentDescription("Options for " + (item.title.isEmpty() ? "Untitled page" : item.title));
            line.addView(more); list.addView(line);
        }
        list.addView(label("Tap to open. Hold ≡ and drag above or below a section to reorder. Use ⋮ to rename or trash.", 14));
    }
    private void bookMenu() {
        new AlertDialog.Builder(this).setTitle(book.title)
                .setItems(new String[]{"Rename book", "Writing settings"}, (d, i) -> {
                    if (i == 0) prompt("Book name", book.title, value -> { book.title = value; app.save(); showBook(); });
                    else settings();
                }).show();
    }
    private void transferMenu() {
        if (app.transferring) return;
        new AlertDialog.Builder(this).setTitle("Backup and import")
                .setItems(new String[]{"Save full library backup", "Import library backup as new books", "Import text file as a new book"}, (dialog, item) -> {
                    saveNow();
                    Intent intent = new Intent(item == 0 ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType(item == 2 ? "text/*" : "application/json");
                    if (item == 0) intent.putExtra(Intent.EXTRA_TITLE, "InvisibleInk-library.json");
                    startActivityForResult(intent, 700 + item);
                }).setNegativeButton("Cancel", null).show();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == 700) app.exportLibrary(data.getData());
        if (request == 701 || request == 702) app.importDocument(data.getData(), request == 702, () -> {
            if (!isDestroyed()) {
                if (libraryScreen) showLibrary(); else refresh();
            }
        });
    }
    private void restoreSection() {
        List<Notebook.Section> trashed = new ArrayList<>(); List<String> names = new ArrayList<>();
        for (Notebook.Section s : book.sections) if (s.trashed) {
            trashed.add(s); names.add(s.title.isEmpty() ? "Untitled page" : s.title);
        }
        new AlertDialog.Builder(this).setTitle("Restore page")
                .setItems(names.toArray(new String[0]), (d, i) -> {
                    trashed.get(i).trashed = false; app.save(); showBook();
                }).setNegativeButton("Close", null).show();
    }
    private String statusDetails() {
        String saving=app.saveError!=null?app.saveError:app.unsaved()?"Saving…":"Saved on this tablet";
        String pending=section!=null&&!libraryScreen?getResources().getQuantityString(R.plurals.pending_status,section.pending.size(),section.pending.size()):"";
        return getString(R.string.desk_status,saving,app.recognitionStatus,pending);
    }
    private void settings() {
        LinearLayout settings = new LinearLayout(this); settings.setOrientation(LinearLayout.VERTICAL);
        settings.setPadding(dp(20), dp(4), dp(20), dp(8));
        settings.addView(button(InkPalette.dark(this) ? "Light mode" : "Dark mode", this::toggleDark));
        TextView details=label(statusDetails(),14);details.setPadding(0,dp(8),0,dp(12));settingsStatus=details;settings.addView(details);
        settings.addView(label("English recognition runs on this tablet after a one-time model download. Handwriting is retained if recognition fails.", 14));
        settings.addView(button(app.ready ? "English model installed" : "Download English model", app::downloadModel));
        settings.addView(button("Retry saving", app::save));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Writing settings").setView(settings).setPositiveButton("Done",null).create();
        dialog.setOnDismissListener(d -> {if(settingsStatus==details)settingsStatus=null;});dialog.show();
    }
    private void slider(LinearLayout parent, String name, long value, java.util.function.LongConsumer changed) {
        TextView label = label(String.format(Locale.CANADA, "%s: %.1f s", name, value / 1000.0), 16);
        parent.addView(label); SeekBar slider = new SeekBar(this); slider.setMax(50); slider.setProgress((int)value / 100);
        parent.addView(slider); slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                label.setText(String.format(Locale.CANADA, "%s: %.1f s", name, progress / 10.0));
            }
            public void onStartTrackingTouch(SeekBar bar) { }
            public void onStopTrackingTouch(SeekBar bar) { changed.accept(bar.getProgress() * 100L); }
        });
    }
    private void saveNow() {
        handler.removeCallbacks(autosave);
        if (ink != null) { ink.finishPartial(); ink.seal(); }
        app.save();
    }
    @Override protected void onPause() { if (app.library != null) saveNow(); super.onPause(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("controlsCollapsed",controlsCollapsed);out.putBoolean("pagesVisible",pagesVisible);out.putString("mode", mode); out.putBoolean("library", libraryScreen); super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null); app.listener = null; super.onDestroy();
    }
    /** Measure both panes in one pass, including during IME animation and rotation. */
    private final class Workspace extends android.view.ViewGroup {
        Workspace() { super(MainActivity.this); }
        @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(-1, -1); }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
            int exactWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
            dates.measure(exactWidth, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            int caption = dates.getVisibility() == GONE ? 0 : dates.getMeasuredHeight();
            int available = Math.max(0, height - caption);
            int prose = mode.equals("Write") ? 0 : available;
            editor.measure(exactWidth, MeasureSpec.makeMeasureSpec(prose, MeasureSpec.EXACTLY));
            ink.measure(exactWidth, MeasureSpec.makeMeasureSpec(available - prose, MeasureSpec.EXACTLY));
            setMeasuredDimension(width, height);
        }
        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int y = dates.getVisibility() == GONE ? 0 : dates.getMeasuredHeight();
            dates.layout(0, 0, getMeasuredWidth(), y);
            editor.layout(0, y, getMeasuredWidth(), y + editor.getMeasuredHeight());
            y += editor.getMeasuredHeight();
            ink.layout(0, y, getMeasuredWidth(), y + ink.getMeasuredHeight());
        }
    }
    // This Activity uses the platform Material theme, not AppCompat's tinting delegates.
    @android.annotation.SuppressLint("AppCompatCustomView")
    private final class CursorEditor extends EditText {
        CursorEditor() { super(MainActivity.this); }
        @Override protected void onSelectionChanged(int start, int end) {
            super.onSelectionChanged(start, end);
            if (!updating && section != null) {
                section.caret = Math.max(0, start);
                updateExcerpt();
                if (ink != null && !ink.isWriting()) ink.seal();
            }
        }
    }
}
