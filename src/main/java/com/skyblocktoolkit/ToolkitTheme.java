package com.skyblocktoolkit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import java.util.IdentityHashMap;
import java.util.Map;
/** Restrained shared colors and small native-pixel corner radii. */
public final class ToolkitTheme {
    private static final Map<Item,ItemStack> ICON_CACHE=new IdentityHashMap<>();
    /** Returns a cached display stack, or ItemStack.EMPTY before MC 26.2 binds item components. */
    public static ItemStack iconStack(ItemLike item){
        if(item==null)return ItemStack.EMPTY;
        Item asItem=item.asItem();
        if(asItem==null)return ItemStack.EMPTY;
        ItemStack cached=ICON_CACHE.get(asItem);
        if(cached!=null)return cached;
        try{
            ItemStack stack=new ItemStack(asItem);
            if(!stack.isEmpty())ICON_CACHE.put(asItem,stack);
            return stack;
        }catch(NullPointerException|IllegalStateException ignored){
            return ItemStack.EMPTY;
        }
    }
    public static ToolkitPalette palette(){
        var menu=ToolkitAppearance.menu();
        return ToolkitConfig.get().lightMode?menu.light():menu.dark();
    }
    public static final int MONEY_TIMER=0xFF67C982,MONEY_TRACK=0xFF10291B,MONEY_HIGHLIGHT=0xFF8DDEA3,MONEY_SHADOW=0xFF398953;
    public static final int XP_TIMER=0xFF9D9AEB,XP_TRACK=0xFF201D35,XP_HIGHLIGHT=0xFFBBB8FA,XP_SHADOW=0xFF6C68A8;
    public static final int CHEF_TIMER=0xFFF5A623;
    // Gameplay notifications stay neutral and translucent in either menu theme.
    public static final int ALERT_SURFACE=0x6613171C,ALERT_TEXT=0xFFE4E7EC,ALERT_MUTED=0xFFC1C7D0;
    public static final float MENU_TEXT_SCALE=.85f,MENU_HELP_SCALE=.75f;
    public static int textWidth(Font font,String text){return (int)Math.ceil(font.width(text)*MENU_TEXT_SCALE);}
    public static String clipText(Font font,Component text,int width){return font.substrByWidth(text,(int)(width/MENU_TEXT_SCALE)).getString();}
    public static void text(GuiGraphicsExtractor g,Font font,String text,int x,int y,int color){
        drawText(g,font,text,x,y,color,MENU_TEXT_SCALE,false);
    }
    static void text(GuiGraphicsExtractor g,Font font,String text,int x,int y,int color,float scale){
        drawText(g,font,text,x,y,color,scale,false);
    }
    public static void drawText(GuiGraphicsExtractor g,Font font,String text,float x,float y,int color,float scale,boolean shadow){
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale,scale);
        g.text(font,text,0,0,color,shadow);g.pose().popMatrix();
    }
    public static void drawItem(GuiGraphicsExtractor g,ItemStack stack,float x,float y,int size){
        if(stack==null||stack.isEmpty())return;
        float f=size/16f;
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(f,f);
        g.item(stack,0,0);g.pose().popMatrix();
    }
    public static void previewStage(GuiGraphicsExtractor g,int x,int y,int w,int h,float baseW,float baseH,float minScale,float maxScale,Runnable draw){
        float fit=Math.clamp(Math.min((w-8f)/baseW,(h-6f)/baseH),minScale,maxScale);
        g.pose().pushMatrix();
        g.pose().translate(x+(w-baseW*fit)/2f,y+(h-baseH*fit)/2f);
        g.pose().scale(fit,fit);
        draw.run();
        g.pose().popMatrix();
    }
    public static void progressBar(GuiGraphicsExtractor g,int x,int y,int w,int h,int r,float progress,int track,int fill){
        if(r>0)fillRound(g,x,y,w,h,r,track);else g.fill(x,y,x+w,y+h,track);
        int fw=Math.clamp(Math.round(w*progress),0,w);
        if(fw>0){if(r>0)fillRound(g,x,y,fw,h,r,fill);else g.fill(x,y,x+fw,y+h,fill);}
    }
    public static String stripFormatting(String s){
        if(s==null)return "";
        var out=new StringBuilder(s.length());
        for(int i=0;i<s.length();i++){
            if(s.charAt(i)=='§'&&i+1<s.length()){i++;continue;}
            out.append(s.charAt(i));
        }
        return out.toString();
    }
    /** Quiet helper text, aligned with its owning control rather than the section edge. */
    public static void hint(GuiGraphicsExtractor g,Font font,String text,int x,int y,int width){
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(MENU_HELP_SCALE,MENU_HELP_SCALE);
        g.text(font,font.substrByWidth(Component.literal(text),(int)(width/MENU_HELP_SCALE)).getString(),0,0,palette().muted(),false);
        g.pose().popMatrix();
    }
    private static final int MAX_CACHED_RADIUS=16;
    private static final int[][] ROUND_INSETS=new int[MAX_CACHED_RADIUS+1][];
    static {
        for(int r=0;r<=MAX_CACHED_RADIUS;r++){
            ROUND_INSETS[r]=new int[r];
            for(int row=0;row<r;row++){
                double distance=r-row-.5;
                ROUND_INSETS[r][row]=(int)Math.ceil(r-Math.sqrt(r*r-distance*distance));
            }
        }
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
        if(!compact)g.fill(x+138,y+1,x+139,y+h-1,palette().border());
    }
    public static void brandHeader(GuiGraphicsExtractor g,int x,int y,int w,boolean compact){
        if(compact)g.fill(x+1,y+32,x+w-1,y+33,palette().border());
    }
    public static void shadow(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius){
        int shadow=palette().shadow();
        int outer=(((shadow>>>24)/2)<<24)|(shadow&0x00FFFFFF);
        rounded(g,x-3,y+4,w+6,h+3,radius+2,outer);
        rounded(g,x-1,y+2,w+2,h+1,radius+1,shadow);
    }
    public static void card(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius,int fill,int border){
        fillRound(g,x,y,w,h,radius,fill);
        if(w>radius*2+4&&h>4)g.fill(x+Math.max(2,radius),y+1,x+w-Math.max(2,radius),y+2,palette().sheen());
        outlineRound(g,x,y,w,h,radius,border);
    }
    public static void itemBadge(GuiGraphicsExtractor g,int x,int y,int size){
        itemBadge(g,x,y,size,false);
    }
    public static void itemBadge(GuiGraphicsExtractor g,int x,int y,int size,boolean highlighted){
        var p=palette();
        fillRound(g,x,y,size,size,5,p.recessed());
        outlineRound(g,x,y,size,size,5,highlighted?p.accentTrack():p.border());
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
        if(r<=MAX_CACHED_RADIUS&&row>=0&&row<r)return ROUND_INSETS[r][row];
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
    /** Crisp 9x9 pixel icons for sidebar navigation, search, and utility actions. */
    public static void navIcon(GuiGraphicsExtractor g,String id,int x,int y,int color){
        if(id==null)return;
        switch(id){
            case "farm"->{
                // Sprout/leaf stalk
                g.fill(x+4,y+2,x+5,y+8,color);
                g.fill(x+1,y+2,x+4,y+3,color);g.fill(x+2,y+3,x+4,y+4,color);
                g.fill(x+5,y+1,x+8,y+2,color);g.fill(x+5,y+2,x+7,y+3,color);
                g.fill(x+2,y+7,x+7,y+8,color);
            }
            case "fish"->{
                // Sleek fish silhouette
                g.fill(x+3,y+2,x+7,y+3,color);
                g.fill(x+2,y+3,x+8,y+6,color);
                g.fill(x+3,y+6,x+7,y+7,color);
                g.fill(x,y+2,x+2,y+4,color);
                g.fill(x,y+5,x+2,y+7,color);
            }
            case "boost"->{
                // Lightning bolt
                g.fill(x+4,y+1,x+7,y+2,color);
                g.fill(x+3,y+2,x+6,y+4,color);
                g.fill(x+2,y+4,x+7,y+5,color);
                g.fill(x+4,y+5,x+6,y+7,color);
                g.fill(x+3,y+7,x+5,y+8,color);
            }
            case "haul"->{
                // Chest / crate
                g.outline(x+1,y+1,7,7,color);
                g.fill(x+1,y+4,x+8,y+5,color);
                g.fill(x+4,y+3,x+5,y+6,color);
            }
            case "stats"->{
                // 3 ascending bar columns
                g.fill(x+1,y+5,x+3,y+8,color);
                g.fill(x+4,y+3,x+6,y+8,color);
                g.fill(x+7,y+1,x+9,y+8,color);
            }
            case "prices"->{
                // Coin / diamond tag
                g.fill(x+4,y+1,x+5,y+2,color);
                g.fill(x+2,y+2,x+7,y+3,color);
                g.fill(x+1,y+3,x+8,y+6,color);
                g.fill(x+2,y+6,x+7,y+7,color);
                g.fill(x+4,y+7,x+5,y+8,color);
            }
            case "hud"->{
                // 4-quadrant HUD frame
                g.fill(x+1,y+1,x+4,y+4,color);
                g.fill(x+5,y+1,x+8,y+4,color);
                g.fill(x+1,y+5,x+4,y+8,color);
                g.outline(x+5,y+5,3,3,color);
            }
            case "utils"->{
                // Dual horizontal slider tracks
                g.fill(x+1,y+2,x+8,y+3,color);
                g.fill(x+2,y+1,x+4,y+4,color);
                g.fill(x+1,y+6,x+8,y+7,color);
                g.fill(x+5,y+5,x+7,y+8,color);
            }
            case "search"->{
                // Magnifying glass
                g.outline(x+1,y+1,5,5,color);
                g.fill(x+5,y+5,x+6,y+6,color);
                g.fill(x+6,y+6,x+7,y+7,color);
                g.fill(x+7,y+7,x+8,y+8,color);
            }
            case "edit_hud"->{
                // 4-corner frame
                g.fill(x+1,y+1,x+4,y+2,color);g.fill(x+1,y+1,x+2,y+4,color);
                g.fill(x+5,y+1,x+8,y+2,color);g.fill(x+7,y+1,x+8,y+4,color);
                g.fill(x+1,y+7,x+4,y+8,color);g.fill(x+1,y+5,x+2,y+8,color);
                g.fill(x+5,y+7,x+8,y+8,color);g.fill(x+7,y+5,x+8,y+8,color);
                g.fill(x+4,y+4,x+5,y+5,color);
            }
            default->{}
        }
    }
}
