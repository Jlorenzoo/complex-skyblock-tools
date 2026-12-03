package com.skyblocktoolkit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.function.*;
/** Native keyboard/narration behavior, with quiet actions, switches and module tiles. */
public final class ToolkitButton extends Button {
    private final int kind;
    private final boolean selected;
    private final BooleanSupplier state;
    private final String label,description;
    private final ItemStack icon;
    private Supplier<String> value;
    private String detailValue;
    private boolean dropdown;
    private BooleanSupplier dropdownOpen;
    private ToolkitButton(int x,int y,int w,int h,String label,OnPress press,int kind,boolean selected,BooleanSupplier state,ItemStack icon,String description){
        super(x,y,w,h,Component.literal(label),press,DEFAULT_NARRATION);this.kind=kind;this.selected=selected;this.state=state;this.icon=icon;this.description=description;this.label=label;
    }
    public static ToolkitButton action(String label,OnPress press,int x,int y,int w,int h){return new ToolkitButton(x,y,w,h,label,press,0,false,null,null,null);}
    public static ToolkitButton accentAction(String label,OnPress press,int x,int y,int w,int h){return pill(label,press,x,y,w,h,true);}
    public static ToolkitButton pill(String label,OnPress press,int x,int y,int w,int h,boolean selected){return new ToolkitButton(x,y,w,h,label,press,15,selected,null,null,null);}
    public static ToolkitButton trashAction(String label,OnPress press,int x,int y,int w){
        return new ToolkitButton(x,y,w,20,label,press,13,false,null,null,null);
    }
    public static ToolkitButton closeAction(String label,OnPress press,int x,int y,int size){
        return new ToolkitButton(x,y,size,size,label,press,14,false,null,null,null);
    }
    public static ToolkitButton nav(String label,OnPress press,int x,int y,int w,int h,boolean selected){return new ToolkitButton(x,y,w,h,label,press,1,selected,null,null,null);}
    public static ToolkitButton toggle(String label,OnPress press,int x,int y,int w,int h,BooleanSupplier state){return new ToolkitButton(x,y,w,h,label,press,2,false,state,null,null);}
    public static ToolkitButton toggle(String label,String description,OnPress press,int x,int y,int w,BooleanSupplier state){
        return new ToolkitButton(x,y,w,28,label,press,2,false,state,null,description);
    }
    public static ToolkitButton tile(String label,String description,ItemStack icon,OnPress press,int x,int y,int w,int h){return new ToolkitButton(x,y,w,h,label,press,3,false,null,icon,description);}
    public static ToolkitButton themeSwitch(OnPress press,int x,int y,boolean lightMode){return new ToolkitButton(x,y,60,22,lightMode?"Light mode":"Dark mode",press,4,lightMode,null,null,null);}
    public static ToolkitButton sessionCard(String date,String duration,String rate,OnPress press,int x,int y,int w){
        var button=new ToolkitButton(x,y,w,26,date,press,12,false,null,null,duration);
        button.detailValue=rate;
        button.setMessage(Component.literal(date+" · "+duration+" · "+rate));
        return button;
    }
    public static ToolkitButton statCard(String label,String value,String details,ItemStack icon,boolean summary,int x,int y,int w){
        var button=new ToolkitButton(x,y,w,summary?38:30,label,b->{},11,summary,null,icon,details);
        button.detailValue=value;
        button.active=false;
        button.setMessage(Component.literal(label+" · "+value+" · "+details));
        return button;
    }
    public static ToolkitButton seasonalCard(String name,String subtitle,ItemStack icon,boolean expanded,OnPress press,int x,int y,int w){
        return new ToolkitButton(x,y,w,32,name,press,6,expanded,null,icon,subtitle);
    }
    public static ToolkitButton topic(String title,String summary,OnPress press,int x,int y,int w){
        ItemStack icon=new ItemStack(switch(title){
            case "Booster timers & alerts", "Booster timers", "Rate tests" -> Items.CLOCK;
            case "Coconut alerts" -> Items.COCOA_BEANS;
            case "Booster history", "Earnings & statistics", "Item statistics" -> Items.GOLD_INGOT;
            case "Crop visibility & HUDs", "Farming" -> Items.WHEAT;
            case "Income sources & shards" -> Items.GOLD_NUGGET;
            case "Regular fishing", "Fishing" -> Items.FISHING_ROD;
            case "XP & Mining", "Mining & XP" -> Items.EXPERIENCE_BOTTLE;
            case "Currency & farming" -> Items.EMERALD;
            case "Player Warp fish (/pw)" -> Items.COD;
            case "Server Shop fish (/sell)" -> Items.COOKED_COD;
            case "Shared prices" -> Items.ENDER_CHEST;
            case "All HUD elements", "Active HUD elements" -> Items.SPYGLASS;
            case "Voice & music" -> Items.NOTE_BLOCK;
            case "Layout & positioning", "Startup & updates", "Startup" -> Items.COMPASS;
            case "Treasure chests", "Current Haul" -> Items.CHEST;
            case "Keybinds", "Keyboard shortcuts" -> Items.REPEATER;
            case "Chat & tooltips", "Chat selection & copy" -> Items.WRITABLE_BOOK;
            case "Auction & sounds", "Auction notifications" -> Items.BELL;
            case "Display & Blackout (AFK)", "Display & visuals" -> Items.SUNFLOWER;
            default -> Items.ENDER_EYE;
        });
        return new ToolkitButton(x,y,w,40,title,press,7,false,null,icon,summary);
    }
    public static ToolkitButton breadcrumb(String category,String topic,OnPress press,int x,int y,int w){
        var button=new ToolkitButton(x,y,w,20,"< All "+category,press,9,false,null,null,topic);
        button.setMessage(Component.literal("< All "+category+" / "+topic));return button;
    }
    public static ToolkitButton disclosure(String title,boolean open,OnPress press,int x,int y,int w){
        var button=new ToolkitButton(x,y,w,20,title,press,8,open,null,null,null);
        button.setMessage(Component.literal(title+": "+(open?"expanded":"collapsed")));return button;
    }
    public static ToolkitButton setting(String label,Supplier<String> value,OnPress press,int x,int y,int w){
        var button=new ToolkitButton(x,y,w,20,label+": "+value.get(),press,5,false,null,null,label);
        button.value=value;return button;
    }
    public static ToolkitButton dropdown(String label,Supplier<String> value,OnPress press,int x,int y,int w){
        var button=setting(label,value,press,x,y,w);
        button.dropdown=true;
        return button;
    }
    public ToolkitButton expanded(BooleanSupplier expanded){
        this.dropdownOpen=expanded;
        return this;
    }
    static void renderBreadcrumb(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,int x,int y,int w,int h,boolean hover,boolean focused,boolean active,String backLabel,String currentLabel){
        var palette=ToolkitTheme.palette();
        boolean hot=hover&&active;
        int borderColor=focused?palette.accent():hot?palette.accentTrack():palette.border();
        ToolkitTheme.fillRound(g,x,y,w,h,4,hot?palette.hover():palette.surface());
        ToolkitTheme.outlineRound(g,x,y,w,h,4,borderColor);
        String back=ToolkitTheme.clipText(font,Component.literal(backLabel),w/2);
        ToolkitTheme.text(g,font,back,x+6,y+6,palette.muted());
        int backW=ToolkitTheme.textWidth(font,back);
        int slashW=ToolkitTheme.textWidth(font,"/");
        ToolkitTheme.text(g,font,"/",x+6+backW+(12-slashW)/2,y+6,palette.muted());
        int offset=backW+18;
        ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(currentLabel),Math.max(0,w-offset-8)),x+offset,y+6,palette.text());
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
        var font=Minecraft.getInstance().font;boolean hover=isHoveredOrFocused()&&active;
        var palette=ToolkitTheme.palette();
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        int borderColor=isFocused()?palette.accent():hover?palette.accentTrack():palette.border();
        if(kind==9){
            renderBreadcrumb(g,font,x,y,w,h,isHoveredOrFocused(),isFocused(),active,label,description);
            return;
        }
        if(kind==8){
            ToolkitTheme.fillRound(g,x,y,w,h,4,hover?palette.hover():palette.surface());
            ToolkitTheme.outlineRound(g,x,y,w,h,4,borderColor);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),w-30),x+6,y+6,selected?palette.accent():palette.text());
            ToolkitTheme.text(g,font,selected?"-":"+",x+w-14,y+6,selected?palette.accent():palette.muted());
            return;
        }
        if(kind==5){
            String current=value.get();
            setMessage(Component.literal(description+": "+current));
            boolean open=dropdown&&dropdownOpen!=null&&dropdownOpen.getAsBoolean();
            int pillBorder=open||isFocused()?palette.accent():hover?palette.accentTrack():palette.border();
            int arrowSpace=dropdown?14:0;
            int valueWidth=Math.min(w/2,Math.max(62,ToolkitTheme.textWidth(font,current)+16+arrowSpace));
            ToolkitTheme.text(g,font,description,x+6,y+6,palette.text());
            ToolkitTheme.fillRound(g,x+w-valueWidth,y+1,valueWidth,18,4,open||hover?palette.hover():palette.surface());
            ToolkitTheme.outlineRound(g,x+w-valueWidth,y+1,valueWidth,18,4,pillBorder);
            String clipped=ToolkitTheme.clipText(font,Component.literal(current),valueWidth-12-arrowSpace);
            ToolkitTheme.text(g,font,clipped,x+w-(valueWidth+arrowSpace+ToolkitTheme.textWidth(font,clipped))/2,y+6,palette.accent());
            if(dropdown){
                if(open){
                    g.fill(x+w-10,y+8,x+w-7,y+9,palette.accent());
                    g.fill(x+w-11,y+9,x+w-6,y+10,palette.accent());
                    g.fill(x+w-12,y+10,x+w-5,y+11,palette.accent());
                }else{
                    g.fill(x+w-12,y+8,x+w-5,y+9,palette.accent());
                    g.fill(x+w-11,y+9,x+w-6,y+10,palette.accent());
                    g.fill(x+w-10,y+10,x+w-7,y+11,palette.accent());
                }
            }
            return;
        }
        if(kind==15){
            int fill=selected?(hover?palette.hover():palette.accentSurface()):(hover?palette.hover():palette.surface());
            int pillBorder=isFocused()?palette.accent():selected?(hover?palette.accent():palette.accentTrack()):(hover?palette.accentTrack():palette.border());
            ToolkitTheme.fillRound(g,x,y,w,h,4,fill);
            ToolkitTheme.outlineRound(g,x,y,w,h,4,pillBorder);
            String text=ToolkitTheme.clipText(font,getMessage(),Math.max(0,w-10));
            int textColor=selected?palette.accent():active?palette.text():palette.muted();
            ToolkitTheme.text(g,font,text,x+(w-ToolkitTheme.textWidth(font,text))/2,y+(h-8)/2,textColor);
            return;
        }
        if(kind==4){
            ToolkitTheme.fillRound(g,x,y,w,h,h/2,palette.surface());
            ToolkitTheme.outlineRound(g,x,y,w,h,h/2,isFocused()?palette.accent():hover?palette.accentTrack():palette.border());
            int segment=(w-4)/2;
            ToolkitTheme.fillRound(g,x+2+(selected?0:segment),y+2,segment,h-4,(h-4)/2,palette.accentTrack());
            sun(g,x+2+segment/2,y+h/2,selected?palette.onAccent():palette.muted());
            moon(g,x+2+segment+segment/2,y+h/2,selected?palette.muted():palette.onAccent(),selected?palette.surface():palette.accentTrack());
            return;
        }
        if(kind==1){
            boolean compactTab=w<72;
            if(compactTab){
                if(selected){
                    ToolkitTheme.fillRound(g,x,y,w,h,4,palette.accentSurface());
                    g.fill(x+6,y+h-2,x+w-6,y+h,palette.brand());
                }else if(hover){
                    ToolkitTheme.fillRound(g,x,y,w,h,4,palette.surface());
                }
                if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.accent());
                String clipped=ToolkitTheme.clipText(font,getMessage(),w-6);
                int tx=x+Math.max(3,(w-ToolkitTheme.textWidth(font,clipped))/2);
                ToolkitTheme.text(g,font,clipped,tx,y+(h-8)/2-(selected?1:0),selected?palette.accent():hover?palette.text():palette.muted());
            }else{
                if(selected){
                    ToolkitTheme.fillRound(g,x,y,w,h,4,palette.accentSurface());
                    ToolkitTheme.fillRound(g,x+2,y+4,2,h-8,1,palette.brand());
                }else if(hover){
                    ToolkitTheme.fillRound(g,x,y,w,h,4,palette.surface());
                }
                if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.accent());
                int pad=8;
                String clipped=ToolkitTheme.clipText(font,getMessage(),w-pad-6);
                ToolkitTheme.text(g,font,clipped,x+pad,y+(h-8)/2,selected?palette.accent():hover?palette.text():palette.muted());
            }
            return;
        }
        if(kind==14){
            if(hover)ToolkitTheme.fillRound(g,x,y,w,h,4,palette.hover());
            if(isFocused()||hover)ToolkitTheme.outlineRound(g,x,y,w,h,4,isFocused()?palette.accent():palette.border());
            int cx=x+w/2,cy=y+h/2,color=hover?palette.text():palette.muted();
            ToolkitTheme.line(g,cx-3,cy-3,cx+3,cy+3,color);
            ToolkitTheme.line(g,cx-3,cy+3,cx+3,cy-3,color);
            return;
        }
        if(kind!=6&&kind!=7&&kind!=11&&kind!=12&&(kind!=2||hover)){
            ToolkitTheme.fillRound(g,x,y,w,h,4,hover?palette.hover():palette.surface());
            ToolkitTheme.outlineRound(g,x,y,w,h,4,kind==2?(isFocused()?palette.accent():palette.border()):borderColor);
        }
        if(kind==13){
            int cx=x+w/2,cy=y+h/2,color=hover?palette.text():palette.muted();
            g.fill(cx-1,cy-5,cx+2,cy-4,color);
            g.fill(cx-5,cy-4,cx+6,cy-3,color);
            g.fill(cx-4,cy-2,cx-3,cy+4,color);
            g.fill(cx+4,cy-2,cx+5,cy+4,color);
            g.fill(cx-4,cy+4,cx+5,cy+5,color);
            g.fill(cx-1,cy-1,cx,cy+3,color);
            g.fill(cx+1,cy-1,cx+2,cy+3,color);
            return;
        }
        if(kind==2){
            boolean enabled=state.getAsBoolean();setMessage(Component.literal(label+": "+(enabled?"on":"off")));
            int cy=description==null?y+h/2:y+9;
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),w-39),x+6,description==null?y+(h-8)/2:y+5,palette.text());
            if(description!=null)ToolkitTheme.hint(g,font,description,x+6,y+15,w-12);
            ToolkitTheme.fillRound(g,x+w-26,cy-5,20,10,5,enabled?palette.accentTrack():palette.track());
            if(!enabled)ToolkitTheme.outlineRound(g,x+w-26,cy-5,20,10,5,palette.border());
            ToolkitTheme.fillRound(g,x+w-(enabled?14:24),cy-3,6,6,3,palette.onAccent());return;
        }
        if(kind==3){
            boolean hasIcon=!icon.isEmpty();
            if(hasIcon)g.item(icon,x+10,y+12);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),w-(hasIcon?52:32)),x+(hasIcon?34:12),y+16,palette.text());
            ToolkitTheme.text(g,font,">",x+w-16,y+16,hover?palette.accent():palette.muted());
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),w-24),x+12,y+43,palette.muted());return;
        }
        if(kind==6||kind==7){
            ToolkitTheme.fillRound(g,x,y,w,h,4,hover?palette.hover():palette.surface());
            ToolkitTheme.outlineRound(g,x,y,w,h,4,borderColor);
            boolean hasIcon=icon!=null&&!icon.isEmpty();
            if(kind==7)ToolkitTheme.itemBadge(g,x+6,y+6,28,hover||isFocused());
            if(hasIcon)g.item(icon,x+(kind==7?12:8),y+(h-16)/2);
            int textX=x+(kind==7?44:hasIcon?30:8);
            int maxTextW=w-(kind==7?70:hasIcon?48:26);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),maxTextW),textX,y+(kind==7?9:6),selected?palette.accent():palette.text());
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),maxTextW),textX,y+(kind==7?24:18),palette.muted());
            String chevron=kind==7?">":selected?"v":">";
            ToolkitTheme.text(g,font,chevron,x+w-14,y+(h-8)/2,hover?palette.accent():palette.muted());return;
        }
        if(kind==11||kind==12){
            ToolkitTheme.fillRound(g,x,y,w,h,4,selected?palette.accentSurface():hover?palette.hover():palette.surface());
            ToolkitTheme.outlineRound(g,x,y,w,h,4,isFocused()?palette.accent():selected||hover?palette.accentTrack():palette.border());
            if(kind==12){
                int textY=y+(h-8)/2;
                int rateWidth=ToolkitTheme.textWidth(font,detailValue);
                int rateX=x+w-rateWidth-24;
                String date=ToolkitTheme.clipText(font,Component.literal(label),w/3);
                int durationX=Math.max(x+w/3+8,x+16+ToolkitTheme.textWidth(font,date));
                ToolkitTheme.text(g,font,date,x+8,textY,palette.text());
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),rateX-durationX-8),durationX,textY,palette.muted());
                ToolkitTheme.text(g,font,detailValue,rateX,textY,palette.accent());
                ToolkitTheme.text(g,font,">",x+w-14,textY,hover?palette.accent():palette.muted());
            }else{
                g.item(icon,x+7,y+(h-16)/2);
                int textX=x+30;
                int valueX=x+w-8-ToolkitTheme.textWidth(font,detailValue);
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),valueX-textX-8),textX,y+(selected?8:5),palette.text());
                ToolkitTheme.text(g,font,detailValue,valueX,y+(selected?8:5),selected?palette.accent():palette.text());
                ToolkitTheme.hint(g,font,description,textX,y+(selected?23:17),w-38);
            }
            return;
        }
        String text=ToolkitTheme.clipText(font,getMessage(),w-12);
        ToolkitTheme.text(g,font,text,x+(w-ToolkitTheme.textWidth(font,text))/2,y+(h-8)/2,active?palette.text():palette.muted());
    }
    private static void sun(GuiGraphicsExtractor g,int cx,int cy,int color){
        ToolkitTheme.rounded(g,cx-3,cy-3,6,6,3,color);
        g.fill(cx-1,cy-7,cx+1,cy-5,color);g.fill(cx-1,cy+5,cx+1,cy+7,color);
        g.fill(cx-7,cy-1,cx-5,cy+1,color);g.fill(cx+5,cy-1,cx+7,cy+1,color);
        g.fill(cx-5,cy-5,cx-4,cy-4,color);g.fill(cx+4,cy-5,cx+5,cy-4,color);
        g.fill(cx-5,cy+4,cx-4,cy+5,color);g.fill(cx+4,cy+4,cx+5,cy+5,color);
    }
    private static void moon(GuiGraphicsExtractor g,int cx,int cy,int color,int background){
        ToolkitTheme.rounded(g,cx-5,cy-6,11,12,5,color);
        ToolkitTheme.rounded(g,cx-1,cy-7,9,10,4,background);
    }
}
