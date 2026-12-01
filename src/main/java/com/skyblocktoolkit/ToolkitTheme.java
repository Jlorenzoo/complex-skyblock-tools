package com.skyblocktoolkit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
/** Restrained shared colors and small native-pixel corner radii. */
public final class ToolkitTheme {
    public static ToolkitPalette palette(){
        var menu=ToolkitAppearance.menu();
        return ToolkitConfig.get().lightMode?menu.light():menu.dark();
    }
    public static final int MONEY_TIMER=0xFF67C982,MONEY_TRACK=0xFF10291B,MONEY_HIGHLIGHT=0xFF8DDEA3,MONEY_SHADOW=0xFF398953;
    public static final int XP_TIMER=0xFF9D9AEB,XP_TRACK=0xFF201D35,XP_HIGHLIGHT=0xFFBBB8FA,XP_SHADOW=0xFF6C68A8;
    // Gameplay notifications stay neutral and translucent in either menu theme.
    public static final int ALERT_SURFACE=0x6613171C,ALERT_TEXT=0xFFE4E7EC,ALERT_MUTED=0xFFC1C7D0;
    public static final float MENU_TEXT_SCALE=.85f,MENU_HELP_SCALE=.75f;
    public static int textWidth(Font font,String text){return (int)Math.ceil(font.width(text)*MENU_TEXT_SCALE);}
    public static String clipText(Font font,Component text,int width){return font.substrByWidth(text,(int)(width/MENU_TEXT_SCALE)).getString();}
    public static void text(GuiGraphicsExtractor g,Font font,String text,int x,int y,int color){
        text(g,font,text,x,y,color,MENU_TEXT_SCALE);
    }
    static void text(GuiGraphicsExtractor g,Font font,String text,int x,int y,int color,float scale){
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale,scale);
        g.text(font,text,0,0,color,false);g.pose().popMatrix();
    }
    /** Quiet helper text, aligned with its owning control rather than the section edge. */
    public static void hint(GuiGraphicsExtractor g,Font font,String text,int x,int y,int width){
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(MENU_HELP_SCALE,MENU_HELP_SCALE);
        g.text(font,font.substrByWidth(Component.literal(text),(int)(width/MENU_HELP_SCALE)).getString(),0,0,palette().muted(),false);
        g.pose().popMatrix();
    }
    private ToolkitTheme(){}
    /** Static, native-pixel line primitive for icons and borders. */
    public static void line(GuiGraphicsExtractor g,int x,int y,int endX,int endY,int color){
        int dx=Math.abs(endX-x),dy=-Math.abs(endY-y),sx=x<endX?1:-1,sy=y<endY?1:-1,error=dx+dy;
        while(true){
            g.fill(x,y,x+1,y+1,color);
            if(x==endX&&y==endY)break;
            int twice=2*error;
            if(twice>=dy){error+=dy;x+=sx;}
            if(twice<=dx){error+=dx;y+=sy;}
        }
    }
    public static void brandFrame(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean compact){
        var p=palette();
        int railW=Math.max(0,Math.min(w-16,compact?84:112));
        if(railW>0)g.fill(x+8,y,x+8+railW,y+2,p.brand());
        if(!compact)g.fill(x+132,y+1,x+133,y+h-1,p.border());
    }
    public static void brandHeader(GuiGraphicsExtractor g,int x,int y,int w,boolean compact){
        if(compact)g.fill(x+1,y+35,x+w-1,y+36,palette().border());
    }
    public static void shadow(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius){
        rounded(g,x-2,y+3,w+4,h+2,radius+1,palette().shadow());
    }
    public static void itemBadge(GuiGraphicsExtractor g,int x,int y,int size){
        itemBadge(g,x,y,size,false);
    }
    public static void itemBadge(GuiGraphicsExtractor g,int x,int y,int size,boolean highlighted){
        var p=palette();
        fillRound(g,x,y,size,size,4,p.sidebar());
        outlineRound(g,x,y,size,size,4,highlighted?p.accentTrack():p.border());
    }
    public static void fillRound(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius,int color){
        rounded(g,x,y,w,h,radius,color);
    }
    public static void outlineRound(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius,int color){
        if(w<=0||h<=0)return;
        int r=Math.clamp(radius,0,Math.min(w,h)/2);
        if(r<=0){g.outline(x,y,w,h,color);return;}
        int topInset=roundInset(r,0);
        g.fill(x+topInset,y,x+w-topInset,y+1,color);
        if(h>1)g.fill(x+topInset,y+h-1,x+w-topInset,y+h,color);
        if(h>2*r)g.fill(x,y+r,x+1,y+h-r,color);
        if(w>1&&h>2*r)g.fill(x+w-1,y+r,x+w,y+h-r,color);
        for(int row=1;row<r;row++){
            int cur=roundInset(r,row),prev=roundInset(r,row-1),next=row+1<r?roundInset(r,row+1):0;
            int span=Math.max(1,Math.max(prev,next)-cur);
            int topY=y+row,botY=y+h-1-row;
            g.fill(x+cur,topY,x+cur+span,topY+1,color);
            g.fill(x+w-cur-span,topY,x+w-cur,topY+1,color);
            if(botY>topY){
                g.fill(x+cur,botY,x+cur+span,botY+1,color);
                g.fill(x+w-cur-span,botY,x+w-cur,botY+1,color);
            }
        }
    }
    private static int roundInset(int r,int row){
        double distance=r-row-.5;
        return (int)Math.ceil(r-Math.sqrt(r*r-distance*distance));
    }
    public static void rounded(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius,int color){
        if(w<=0||h<=0)return;
        int r=Math.clamp(radius,0,Math.min(w,h)/2);
        if(r<=0){g.fill(x,y,x+w,y+h,color);return;}
        g.fill(x,y+r,x+w,y+h-r,color);
        for(int row=0;row<r;row++){
            int inset=roundInset(r,row);
            g.fill(x+inset,y+row,x+w-inset,y+row+1,color);
            g.fill(x+inset,y+h-row-1,x+w-inset,y+h-row,color);
        }
    }
}
