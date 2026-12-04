package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.*;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quests.*;

/** Owns all repeated FDF instances; no global-name lookups for quest/item rows. */
public final class QuestDialogController {
    private final GameUI root;
    private final Viewport viewport;
    private final CSimulation simulation;
    private final UIFrame dialog;
    private final UIFrame mainContainer, optionalContainer, itemContainer;
    private final StringFrame detailsTitle;
    private final TextAreaFrame description;
    private final List<Row> mainRows = new ArrayList<>(), optionalRows = new ArrayList<>();
    private final List<UIFrame> itemRows = new ArrayList<>();
    private final GlueTextButtonFrame mainPrevious, mainNext, optionalPrevious, optionalNext;
    private long revision = -1;
    private int mainPage, optionalPage;
    private CQuest selected;
    private static final int PAGE_SIZE = 3;
    private UIFrame acceptButton;

    public QuestDialogController(GameUI root, Viewport viewport, CSimulation simulation, Runnable close) {
        this.root=root; this.viewport=viewport; this.simulation=simulation;
        this.dialog=root.createFrameScoped("QuestDialog",root);
        root.add(dialog);
        dialog.addSetPoint(new SetPoint(FramePoint.CENTER,root,FramePoint.CENTER,0,GameUI.convertY(viewport,0.02f)));
        text("QuestTitleValue","任务");
        text("QuestSubtitleValue", "");
        mainContainer=find(dialog,"QuestMainContainer"); optionalContainer=find(dialog,"QuestOptionalContainer");
        itemContainer=find(dialog,"QuestItemListContainer");
        detailsTitle=(StringFrame)find(dialog,"QuestDetailsTitle");
        description=(TextAreaFrame)find(dialog,"QuestDisplay");
        ((GlueTextButtonFrame)find(dialog,"QuestAcceptButton")).setOnClick(close);
        acceptButton=find(dialog,"QuestAcceptButton");
        for(int i=0;i<PAGE_SIZE;i++) { mainRows.add(new Row(mainContainer,i)); optionalRows.add(new Row(optionalContainer,i)); }
        mainPrevious=pageButton(mainContainer,"<",0,()->{mainPage=Math.max(0,mainPage-1);refresh();});
        mainNext=pageButton(mainContainer,">",0.175f,()->{mainPage++;refresh();});
        optionalPrevious=pageButton(optionalContainer,"<",0,()->{optionalPage=Math.max(0,optionalPage-1);refresh();});
        optionalNext=pageButton(optionalContainer,">",0.175f,()->{optionalPage++;refresh();});
        for(int i=0;i<4;i++) {
            UIFrame row=root.createFrameScoped("QuestItemListItem",itemContainer);
            ((AbstractUIFrame)itemContainer).add(row);
            row.setWidth(GameUI.convertX(viewport,0.39f));
            row.addSetPoint(new SetPoint(FramePoint.TOPLEFT,itemContainer,FramePoint.TOPLEFT,0,GameUI.convertY(viewport,-0.013f*i)));
            itemRows.add(row);
        }
        dialog.positionBounds(root,viewport);
        hide();
    }
    private GlueTextButtonFrame pageButton(UIFrame owner,String label,float x,Runnable action) {
        GlueTextButtonFrame button=(GlueTextButtonFrame)root.createFrameScoped("EscMenuButtonTemplate",owner);
        ((AbstractUIFrame)owner).add(button);
        button.setWidth(GameUI.convertX(viewport,0.03f));button.setHeight(GameUI.convertY(viewport,0.016f));
        button.addSetPoint(new SetPoint(FramePoint.TOPLEFT,owner,FramePoint.BOTTOMLEFT,GameUI.convertX(viewport,x),0));
        StringFrame text=(StringFrame)root.createFrameScoped("EscMenuButtonTextTemplate",button);
        text.setSetAllPoints(true);root.setText(text,label);button.setButtonText(text);button.setOnClick(action);
        return button;
    }
    public UIFrame touchDown(float x,float y,int button){return dialog.touchDown(x,y,button);}
    public UIFrame touchUp(float x,float y,int button){return dialog.touchUp(x,y,button);}
    /** Diagnostic: where the dialog and the accept button actually sit, in the same space the touch handler uses. */
    public String debugBounds() {
        return "dlgCenter=" + (int) dialog.getFramePointX(FramePoint.CENTER) + ","
                + (int) dialog.getFramePointY(FramePoint.CENTER)
                + " dlgW=" + (int) dialog.getAssignedWidth() + " dlgH=" + (int) dialog.getAssignedHeight()
                + " rootCenter=" + (int) root.getFramePointX(FramePoint.CENTER) + ","
                + (int) root.getFramePointY(FramePoint.CENTER) + " visible=" + dialog.isVisible()
                + (acceptButton == null ? " accept=null"
                        : " accept=" + (int) acceptButton.getFramePointX(FramePoint.CENTER) + ","
                                + (int) acceptButton.getFramePointY(FramePoint.CENTER) + " "
                                + (int) acceptButton.getAssignedWidth() + "x"
                                + (int) acceptButton.getAssignedHeight());
    }
    public boolean isVisible(){return dialog.isVisible();}
    public void show(){setVisible(dialog,true);revision=-1;refresh();}
    public void hide(){setVisible(dialog,false);}
    public void update(){if(isVisible() && revision!=simulation.getQuestRevision()) refresh();}
    public void resize(){dialog.positionBounds(root,viewport);}
    private List<CQuest> quests(boolean required) {
        List<CQuest> quests=new ArrayList<>();
        for(CQuest q:simulation.getQuests()) if(q.isEnabled() && q.isDiscovered() && q.isRequired()==required) quests.add(q);
        return quests;
    }
    private void refresh() {
        List<CQuest> main=quests(true), optional=quests(false);
        mainPage=Math.min(mainPage,Math.max(0,(main.size()-1)/PAGE_SIZE));
        optionalPage=Math.min(optionalPage,Math.max(0,(optional.size()-1)/PAGE_SIZE));
        if(selected==null || !simulation.getQuests().contains(selected) || !selected.isDiscovered() || !selected.isEnabled())
            selected=!main.isEmpty()?main.get(0):!optional.isEmpty()?optional.get(0):null;
        updateRows(mainRows,main,mainPage); updateRows(optionalRows,optional,optionalPage);
        mainPrevious.setEnabled(mainPage>0); mainNext.setEnabled((mainPage+1)*PAGE_SIZE<main.size());
        optionalPrevious.setEnabled(optionalPage>0); optionalNext.setEnabled((optionalPage+1)*PAGE_SIZE<optional.size());
        root.setText(detailsTitle,selected==null?"暂无已发现任务":resolve(selected.getTitle()));
        List<String> lines=new ArrayList<>();
        if(selected!=null) {
            // Keep text visible within the stock fixed-height item list. Overflow conditions
            // continue in the scrollable description, so no quest condition is silently lost.
            if(selected.getItems().size()>itemRows.size()) for(int i=itemRows.size();i<selected.getItems().size();i++)
                lines.add(itemText(selected.getItems().get(i)));
            lines.addAll(Arrays.asList(resolve(selected.getDescription()).replace("|n","\n").split("\n",-1)));
        }
        for(int i=0;i<itemRows.size();i++) {
            UIFrame frame=itemRows.get(i);
            boolean visible=selected!=null&&i<selected.getItems().size();setVisible(frame,visible);
            if(visible) root.setText((StringFrame)find(frame,"QuestItemListItemTitle"),itemText(selected.getItems().get(i)));
        }
        List<String> wrapped=new ArrayList<>();
        final com.badlogic.gdx.graphics.g2d.BitmapFont font=root.generateFont(0.011f);
        final com.badlogic.gdx.graphics.g2d.GlyphLayout layout=new com.badlogic.gdx.graphics.g2d.GlyphLayout();
        final float maxWidth=GameUI.convertX(viewport,0.365f);
        for(String paragraph:lines) {
            StringBuilder line=new StringBuilder();
            for(int offset=0;offset<paragraph.length();) {
                int point=paragraph.codePointAt(offset);offset+=Character.charCount(point);
                if(point=='|' && offset<paragraph.length()) {
                    char code=paragraph.charAt(offset);
                    int length=(code=='c'||code=='C')?9:(code=='r'||code=='R')?1:0;
                    if(length>0&&offset+length<=paragraph.length()){line.append('|').append(paragraph,offset,offset+length);offset+=length;continue;}
                }
                String character=new String(Character.toChars(point));
                layout.setText(font,(line.toString()+character).replaceAll("(?i)\\|c[0-9a-f]{8}|\\|r",""));
                if(layout.width>maxWidth&&line.length()>0){wrapped.add(line.toString());line.setLength(0);}
                line.append(character);
            }
            wrapped.add(line.toString());
        }
        description.setItems(wrapped,root,viewport);
        dialog.positionBounds(root,viewport);
        revision=simulation.getQuestRevision();
    }
    private String itemText(CQuestItem item){return (item.isCompleted()?"|cff808080[x] ":"[ ] ")+resolve(item.getDescription())+"|r";}
    private void updateRows(List<Row> rows,List<CQuest> quests,int page) {
        for(int i=0;i<rows.size();i++) rows.get(i).set(page*PAGE_SIZE+i<quests.size()?quests.get(page*PAGE_SIZE+i):null);
    }
    private String resolve(String value) {
        if (value == null) return "";
        if (!value.matches("TRIGSTR_[0-9]+")) return value;
        String resolved = root.getTrigStr(value);
        if (resolved == null) { System.err.println("[War3Missing] quest string="+value); return value; }
        return resolved;
    }
    private void text(String name,String value){root.setText((StringFrame)find(dialog,name),value);}
    public static UIFrame find(UIFrame frame,String name) {
        if(frame==null)return null;
        if(name.equals(frame.getName()))return frame;
        if(frame instanceof AbstractUIFrame) {
            ListIterator<UIFrame> it=((AbstractUIFrame)frame).getChildIterator();
            while(it.hasPrevious()){UIFrame found=find(it.previous(),name);if(found!=null)return found;}
        }
        return null;
    }
    public static void setVisible(UIFrame frame,boolean visible) {
        if(frame==null)return;frame.setVisible(visible);
        if(frame instanceof AbstractUIFrame){ListIterator<UIFrame> it=((AbstractUIFrame)frame).getChildIterator();while(it.hasPrevious())setVisible(it.previous(),visible);}
    }
    private final class Row {
        final UIFrame frame;
        final StringFrame title,status;
        final GlueButtonFrame button;
        final TextureFrame icon;
        CQuest quest;
        String lastIcon="";
        Row(UIFrame owner,int index) {
            frame=root.createFrameScoped("QuestListItem",owner);((AbstractUIFrame)owner).add(frame);
            frame.setWidth(GameUI.convertX(viewport,0.205f));
            frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT,owner,FramePoint.TOPLEFT,0,GameUI.convertY(viewport,-0.036f*index)));
            title=(StringFrame)find(frame,"QuestListItemTitle");status=(StringFrame)find(frame,"QuestListItemComplete");
            button=(GlueButtonFrame)find(frame,"QuestListItemButton");button.setOnClick(()->{selected=quest;refresh();});
            UIFrame iconContainer=find(frame,"QuestListItemIconContainer");
            icon=new TextureFrame(null,iconContainer,false,null);icon.setSetAllPoints(true);((AbstractUIFrame)iconContainer).add(icon);
        }
        void set(CQuest value) {
            quest=value;setVisible(frame,value!=null);if(value==null)return;
            root.setText(title,(value.isCompleted()?"|cff808080":"")+resolve(value.getTitle())+"|r");
            root.setText(status,value.isFailed()?"失败":value.isCompleted()?"完成":"");
            setVisible(find(frame,"QuestListItemFailedHighlight"),value.isFailed());
            setVisible(find(frame,"QuestListItemCompletedHighlight"),value.isCompleted());
            setVisible(find(frame,"QuestListItemSelectedHighlight"),value==selected);
            if(!lastIcon.equals(value.getIconPath())) {
                lastIcon=value.getIconPath();
                Texture texture=lastIcon.isEmpty()?null:root.loadTexture(lastIcon);
                icon.setTexture(texture);
                if(texture==null&&!lastIcon.isEmpty())System.err.println("[War3Missing] quest icon="+lastIcon);
            }
            icon.setVisible(!lastIcon.isEmpty());
        }
    }
}
