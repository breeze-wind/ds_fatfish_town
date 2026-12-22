package io.github.breezewind.mori;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Tiled screentone on tinted paper. */
final class Cove extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;

    private int theme;

    static final int[][] SKY={
        {0xff262751,0xff505ea6,0xffa998db,0xffffcfbb},
        {0xff12385b,0xff227595,0xff7cd9ce,0xffffefcb},
        {0xff552e59,0xffa45988,0xffffa797,0xffffe8b1}
    };
    static final int[][] SEA={
        {0xff656bb1,0xffa8bafa,0xffe2eaff,0xfff5f6fc},
        {0xff479cac,0xffa4dad9,0xffd8f4f1,0xffeffafa},
        {0xffbb779f,0xfff1b9c0,0xffffe1dc,0xfffff3ed}
    };
    void style(int index, boolean animate) {
        theme=index;
        invalidateSelf();
    }
    Cove(float density) {
        dp=density;
        int pitch=Math.max(4,Math.round(dp*6));
        Bitmap tile=Bitmap.createBitmap(pitch,pitch,Bitmap.Config.ARGB_8888);
        Paint dot=new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(0x09333475);
        new Canvas(tile).drawCircle(pitch/2f,pitch/2f,dp*.7f,dot);
        p.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }
    @Override public void draw(Canvas c){
        c.drawColor(SEA[theme][3]);
        c.drawRect(getBounds(),p);
    }
    @Override public void setAlpha(int a){p.setAlpha(a);}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}

/** Print-style splash panel. Crop around the eyes when the IME reduces available space. */
final class SummerPanel extends android.widget.FrameLayout {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shade=new Paint();
    private final RectF dst=new RectF();
    private final float dp;
    private final Bitmap art;
    final Bitmap avatar;
    boolean empty=true;
    private int signal;
    void setMood(PetPortrait.Mood mood){
        signal=mood==PetPortrait.Mood.LISTENING ? 0xff59f3d8
            : mood==PetPortrait.Mood.SPEAKING ? 0xffffc087
            : mood==PetPortrait.Mood.THINKING ? 0xffbaadff : 0;
        invalidate();
    }

    SummerPanel(MainActivity host){
        super(host);
        dp=getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        try(java.io.InputStream in=host.getAssets().open("summer.webp")){
            art=BitmapFactory.decodeStream(in);
        } catch(java.io.IOException ex){throw new IllegalStateException(ex);}
        avatar=Bitmap.createBitmap(art,654,130,666,666);
    }

    @Override protected void onMeasure(int w,int h){
        int available=MeasureSpec.getSize(h);
        int height=Math.min(Math.round(MeasureSpec.getSize(w)*.74f),
            Math.round(available*(empty?.43f:.25f)));
        if(available<470*dp) height=Math.round(76*dp);
        super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.max(height,Math.round(76*dp)),MeasureSpec.EXACTLY));
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float scale=Math.max((float)w/art.getWidth(),(float)h/art.getHeight());
        float x=(w-art.getWidth()*scale)*.64f;
        float y=Math.min(0,Math.max(h-art.getHeight()*scale,h*.34f-art.getHeight()*scale*.43f));
        dst.set(x,y,x+art.getWidth()*scale,y+art.getHeight()*scale);
        shade.setShader(new LinearGradient(0,Math.max(0,h-116*dp),0,h,
            new int[]{0x00101b47,0x8c101633,0xf2131738},null,Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c){
        c.drawBitmap(art,null,dst,ink);
        c.drawRect(0,0,getWidth(),getHeight(),shade);
        if(signal!=0){
            ink.setColor(signal);
            c.drawRect(0,getHeight()-dp*2,getWidth(),getHeight(),ink);
            ink.setColor(Color.WHITE);
        }
    }
}

final class Ink extends Drawable {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int kind, size;
    Ink(MainActivity host,int kind) {
        this.kind=kind;
        size=host.dp(22);
        pen.setColor(kind==1 || kind==0 || kind==4 ? Color.WHITE : 0xff34477f);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1.9f);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        setBounds(0,0,size,size);
    }
    @Override public int getIntrinsicHeight(){ return size; }
    @Override public int getIntrinsicWidth(){ return size; }
    @Override public void draw(Canvas c) {
        c.save();
        c.translate(getBounds().left,getBounds().top);
        c.scale(size/24f,size/24f);
        switch(kind) {
            case 0:
                c.drawArc(4,4,20,20,-40,290,false,pen);
                c.drawLine(20,4,20,10,pen);c.drawLine(20,10,14,10,pen);break;
            case 1:
                c.drawLine(12,20,12,4,pen);c.drawLine(5,11,12,4,pen);c.drawLine(19,11,12,4,pen);break;
            case 2:
                c.drawRoundRect(9,2,15,15,3,3,pen);c.drawArc(5,6,19,19,0,180,false,pen);
                c.drawLine(12,19,12,22,pen);break;
            case 3:
                c.drawCircle(12,12,9,pen);c.drawLine(12,7,12,17,pen);c.drawLine(7,12,17,12,pen);break;
            case 4:
                pen.setStyle(Paint.Style.FILL);
                for(int x=5;x<=19;x+=7)c.drawCircle(x,12,1.7f,pen);break;
            case 5:
                c.drawLine(6,6,18,18,pen);c.drawLine(18,6,6,18,pen);break;
        }
        c.restore();
    }
    @Override public void setAlpha(int alpha){pen.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter f){pen.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
