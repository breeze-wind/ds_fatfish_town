package io.github.breezewind.mori;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** A scalable dusk seascape, drawn behind the native controls. */
final class Cove extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private boolean compact, moving;
    private int theme;
    private final Runnable frame=this::invalidateSelf;
    static final int[][] SKY={
        {0xff262751,0xff505ea6,0xffa998db,0xffffcfbb},
        {0xff12385b,0xff227595,0xff7cd9ce,0xffffefcb},
        {0xff552e59,0xffa45988,0xffffa797,0xffffe8b1}
    };
    static final int[][] SEA={
        {0xff656bb1,0xffa8bafa,0xffe2eaff,0xfff3f4ff},
        {0xff479cac,0xffa4dad9,0xffd8f4f1,0xffeffafa},
        {0xffbb779f,0xfff1b9c0,0xffffe1dc,0xfffff3ed}
    };
    void style(int index,boolean animate) {
        theme=index;
        moving=animate && android.animation.ValueAnimator.areAnimatorsEnabled();
        unscheduleSelf(frame);
        invalidateSelf();
    }
    Cove(float density) { dp=density; }
    void compact(boolean value) { compact=value; invalidateSelf(); }
    private void line(Canvas c,int color,float width,float x,float y,float x2,float y2){
        p.setColor(color); p.setStrokeWidth(width); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x,y,x2,y2,p);
    }
    private void cloud(Canvas c,float x,float y,float k){
        c.save(); c.translate(x,y); c.scale(k,k);
        p.setColor(0x91fffafd);
        Path a=new Path();
        a.moveTo(-63,0); a.quadTo(-57,-5,-39,-5); a.quadTo(-29,-20,-16,-14);
        a.cubicTo(-9,-40,18,-33,23,-13); a.quadTo(44,-16,48,-4);
        a.quadTo(71,-3,75,0); a.close(); c.drawPath(a,p);
        line(c,0x88ffffff,1,-42,4,32,4);
        c.restore();
    }
    private void hill(Canvas c,int color,float x,float y,float k){
        c.save(); c.translate(x,y); c.scale(k,Math.abs(k)); p.setColor(color);
        Path a=new Path(); a.moveTo(0,0); a.lineTo(0,-54);
        a.cubicTo(31,-58,39,-25,61,-32); a.cubicTo(93,-39,97,-10,127,-14);
        a.quadTo(146,-16,177,0); a.close(); c.drawPath(a,p); c.restore();
    }
    private void beacon(Canvas c,float x,float y,float scale){
        c.save();
        c.translate(x,y);
        c.scale(scale,scale);
        Path beam=new Path();
        beam.moveTo(1,-47);
        beam.lineTo(125,-82);
        beam.lineTo(129,-46);
        beam.close();
        p.setShader(new LinearGradient(0,0,125,0,0x90fff4bf,0x00fff4bf,Shader.TileMode.CLAMP));
        c.drawPath(beam,p);
        p.setShader(null);
        Path tower=new Path();
        tower.moveTo(-8,0); tower.lineTo(-4,-41); tower.lineTo(4,-41); tower.lineTo(8,0); tower.close();
        p.setColor(0xffffecd5); c.drawPath(tower,p);
        p.setColor(0xffd67e81); c.drawRect(-5,-33,5,-26,p);
        c.drawRect(-6,-17,6,-10,p);
        p.setColor(0xff343560); c.drawRect(-7,-43,7,-40,p);
        c.drawRect(-5,-52,5,-43,p);
        Path roof=new Path();
        roof.moveTo(-7,-52);roof.lineTo(0,-59);roof.lineTo(7,-52);roof.close();
        c.drawPath(roof,p);
        p.setColor(0xffffefab); c.drawRect(-3,-50,3,-44,p);
        p.setShader(new RadialGradient(0,-47,19,0xffffe595,0x00ffeb9a,Shader.TileMode.CLAMP));
        c.drawCircle(0,-47,19,p); p.setShader(null);
        c.restore();
    }
    @Override public void draw(Canvas c){
        float w=getBounds().width()/dp, h=getBounds().height()/dp;
        float horizon=Math.min(compact?210:328,h*(compact?.38f:.46f));
        c.save(); c.scale(dp,dp);
        p.setShader(new LinearGradient(0,0,0,horizon,SKY[theme],null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,horizon+1,p); p.setShader(null);
        long now=android.os.SystemClock.uptimeMillis();
        double phase=moving ? (now%7200)*Math.PI/3600 : 0;
        java.util.Random sky=new java.util.Random(41);
        for(int i=0;i<w*.35f;i++){
            float x=sky.nextFloat()*w, y=sky.nextFloat()*horizon;
            p.setColor(0x00ffffff | ((int)(158+92*Math.sin(phase*2+i*1.7))<<24));
            c.drawCircle(x,y,.4f+sky.nextFloat(),p);
            if(i%12==0){
                line(c,0xeeffffff,1,x-3,y,x+3,y);
                line(c,0xeeffffff,1,x,y-5,x,y+5);
            }
        }
        float sun=w*.82f, sy=horizon-69;
        p.setShader(new RadialGradient(sun,sy,78,0xffffefcc,0x00ffdbfe,Shader.TileMode.CLAMP));
        c.drawCircle(sun,sy,78,p);
        p.setShader(null);
        Path moon=new Path();
        moon.addCircle(sun,sy,23,Path.Direction.CW);
        Path shadow=new Path();
        shadow.addCircle(sun+10,sy-8,21,Path.Direction.CW);
        moon.op(shadow,Path.Op.DIFFERENCE);
        p.setColor(0xfffff8dc);
        c.drawPath(moon,p);
        cloud(c,w*.08f,horizon-56,.68f);
        cloud(c,w*.98f,horizon-38,.45f);
        float k=Math.min(w/350f,1.8f);
        hill(c,0xffc2bde1,0,horizon,k*.96f); hill(c,0xffc6bddc,w,horizon,-k*.73f);
        beacon(c,w*.105f,horizon-16*k,Math.min(k,1.24f));
        hill(c,SKY[theme][1],0,horizon,k*.62f); hill(c,SKY[theme][0],w,horizon,-k*.49f);
        p.setShader(new LinearGradient(0,horizon,0,horizon+(compact?190:315),
            SEA[theme],null,Shader.TileMode.CLAMP));
        c.drawRect(0,horizon,w,h,p);p.setShader(null);
        java.util.Random r=new java.util.Random(77);
        for(int i=0;i<w*.72f;i++){
            float x=r.nextFloat()*w, y=horizon+r.nextFloat()*100;
            line(c,0x59ffffff,1,x,y,x+2+r.nextFloat()*15,y);
        }
        for(int i=0;i<25;i++){
            float x=sun+(r.nextFloat()-.5f)*(66-i),y=horizon+2+i*2;
            float glint=(float)Math.sin(phase*2+i)*4;
            line(c,0xaffff4cb,1.6f,x-7+glint,y,x+8+glint,y);
        }
        c.save(); c.translate(w*.19f,horizon+47); c.scale(.54f,.54f);
        Path tail=new Path(); tail.moveTo(-6,0);tail.quadTo(-4,-24,-22,-25);
        tail.quadTo(-36,-26,-39,-42);tail.cubicTo(-26,-35,-11,-46,0,-29);
        tail.cubicTo(9,-51,25,-40,37,-51);tail.quadTo(37,-31,20,-29);
        tail.quadTo(5,-25,6,0);tail.close();p.setColor(0xff566eaa);c.drawPath(tail,p);
        for(int i=0;i<4;i++)line(c,0xccffffff,2,-26+i*4,i*3,26-i*4,i*3);
        c.restore();
        for(int layer=0;layer<3;layer++){
            Path wave=new Path();
            float base=h-46-layer*33;
            wave.moveTo(0,base);
            wave.cubicTo(w*.26f,base-85,w*.65f,base+68,w,base-44);
            wave.lineTo(w,h); wave.lineTo(0,h); wave.close();
            p.setColor(0x0b000000 | (SKY[theme][1]&0xffffff));
            c.drawPath(wave,p);
        }
        c.restore();
        if(moving){
            unscheduleSelf(frame);
            scheduleSelf(frame,now+(compact?180:100));
        }
    }
    @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}

final class Ink extends Drawable {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int kind, size;
    Ink(MainActivity host,int kind) {
        this.kind=kind;
        size=host.dp(22);
        pen.setColor(kind==1 ? Color.WHITE : 0xff34477f);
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
