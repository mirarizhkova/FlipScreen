package dev.rina.flipdeck;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;
import static dev.rina.flipdeck.Ui.*;

final class Panel extends Dialog {
    interface Icon {Drawable get();}
    static final class Choice{
        final String text,desc;final Icon icon;final Runnable action;
        Choice(String title,String desc,Icon icon,Runnable action){
            this.text=title;this.desc=desc;this.icon=icon;this.action=action;
        }
    }
    final Context c;
    final LinearLayout column,body;
    final int margin;
    boolean chosen;
    Panel(Activity a,String title){
        super(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        c=a;requestWindowFeature(Window.FEATURE_NO_TITLE);margin=dp(c,12);
        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setDimAmount(.35f);
        window.setGravity(Gravity.BOTTOM);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        column=new LinearLayout(c);column.setOrientation(LinearLayout.VERTICAL);
        column.setBackground(glass(c,0xF7182133,24));
        column.setPadding(margin,dp(c,8),margin,margin);
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=label(c,title,18,WHITE);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(c,6),0,0,0);heading.setTypeface(Typeface.create("sans-serif-medium",0));
        heading.setMaxLines(1);heading.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        row.addView(heading,new LinearLayout.LayoutParams(0,-1,1));
        TextView close=pill(c,"×",false,this::dismiss);close.setContentDescription("Закрыть");
        row.addView(close,dp(c,36),dp(c,36));
        column.addView(row,-1,dp(c,40));
        body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(c);scroll.addView(body,-1,-2);scroll.setVerticalScrollBarEnabled(false);
        column.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        setContentView(column);
    }
    int maxHeight(){
        WindowManager manager=c.getSystemService(WindowManager.class);
        WindowMetrics metrics=manager.getCurrentWindowMetrics();Rect r=metrics.getBounds();
        Insets safe=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        return Math.max(dp(c,150),Math.min(dp(c,590),r.height()-safe.top-safe.bottom-dp(c,19)));
    }
    @Override public void show(){
        super.show();
        WindowMetrics metrics=c.getSystemService(WindowManager.class).getCurrentWindowMetrics();
        Insets safe=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int w=Math.min(dp(c,460),metrics.getBounds().width()-safe.left-safe.right-dp(c,12));
        column.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(maxHeight(),View.MeasureSpec.AT_MOST));
        getWindow().setLayout(w,Math.min(maxHeight(),column.getMeasuredHeight()));
    }
    LinearLayout.LayoutParams rowLp(int h){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h);lp.topMargin=dp(c,6);return lp;
    }
    Panel note(String text){
        TextView t=label(c,text,13,SUB);t.setGravity(Gravity.START);t.setLineSpacing(dp(c,1),1.04f);
        t.setPadding(dp(c,6),dp(c,3),dp(c,6),dp(c,3));body.addView(t,rowLp(-2));return this;
    }
    Panel option(String text,boolean primary,Runnable action){
        TextView b=pill(c,text,primary,()->{chosen=true;dismiss();action.run();});body.addView(b,rowLp(dp(c,41)));return this;
    }
    Panel option(String text,Runnable action){return option(text,false,action);}
    void picker(ArrayList<Choice> all){
        column.removeViewAt(1);
        EditText search=new EditText(c);search.setSingleLine(true);search.setTextSize(15);
        search.setTextColor(WHITE);search.setHintTextColor(SUB);search.setHint("Поиск");
        search.setBackground(bg(0x24FFFFFF,dp(c,14)));search.setPadding(margin,0,margin,0);
        column.addView(search,rowLp(dp(c,39)));
        ArrayList<Choice> visible=new ArrayList<>(all);
        ListView list=new ListView(c);list.setDivider(new ColorDrawable(0x18FFFFFF));list.setDividerHeight(1);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return visible.size();}
            public Object getItem(int i){return visible.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View unused,android.view.ViewGroup parent){
                Choice choice=visible.get(i);
                LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);
                int p=dp(c,7);row.setPadding(p,p,p,p);
                ImageView icon=new ImageView(c);
                try{icon.setImageDrawable(choice.icon.get());}catch(RuntimeException ignored){}
                row.addView(icon,dp(c,32),dp(c,32));
                LinearLayout copy=new LinearLayout(c);copy.setOrientation(LinearLayout.VERTICAL);
                copy.setPadding(margin,0,0,0);
                TextView t=label(c,choice.text,15,WHITE);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setGravity(Gravity.START);
                copy.addView(t,-1,-2);
                if(!choice.desc.isEmpty()){
                    TextView sub=label(c,choice.desc,11,SUB);sub.setSingleLine();sub.setGravity(Gravity.START);
                    sub.setEllipsize(TextUtils.TruncateAt.END);copy.addView(sub,-1,-2);
                }
                row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,i,id)->{
            Choice item=visible.get(i);c.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
            dismiss();item.action.run();
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int p,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){
                String q=s.toString().trim().toLowerCase(Locale.ROOT);visible.clear();
                for(Choice item:all)if((item.text+" "+item.desc).toLowerCase(Locale.ROOT).contains(q))visible.add(item);
                adapter.notifyDataSetChanged();
            }
        });
        column.addView(list,new LinearLayout.LayoutParams(-1,0,1));show();
        getWindow().setLayout(getWindow().getAttributes().width,maxHeight());
    }
}
