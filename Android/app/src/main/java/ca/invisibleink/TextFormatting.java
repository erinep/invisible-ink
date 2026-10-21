package ca.invisibleink;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Durable character styles; offsets use the same UTF-16 coordinates as text/ink. */
public final class TextFormatting {
    public static final int BOLD=1, ITALIC=2, UNDERLINE=4;
    public static final class Run {
        public int start,length,bits;
        public Run(int start,int length,int bits) { this.start=start;this.length=length;this.bits=bits; }
    }
    public static int at(List<Run> runs,int position) {
        for(Run r:runs) if(position>=r.start && position<r.start+r.length)return r.bits;
        return 0;
    }
    private static void append(List<Run> runs,int start,int length,int bits) {
        if(length<=0 || bits==0)return;
        if(!runs.isEmpty()) {
            Run last=runs.get(runs.size()-1);
            if(last.start+last.length==start && last.bits==bits) {last.length+=length;return;}
        }
        runs.add(new Run(start,length,bits));
    }
    public static boolean all(List<Run> runs,int start,int end,int flag) {
        if(start>=end)return false;
        int covered=start;
        for(Run r:runs) {
            if(r.start+r.length<=covered)continue;
            if(r.start>covered || (r.bits&flag)==0)return false;
            covered=Math.min(end,r.start+r.length);if(covered==end)return true;
        }
        return false;
    }
    public static void toggle(Notebook.Section section,int start,int end,int flag) {
        if(start<0 || end>section.text.length() || start>=end || (flag!=1 && flag!=2 && flag!=4))
            throw new IllegalArgumentException("Invalid formatting range");
        boolean remove=all(section.styles,start,end,flag);
        TreeSet<Integer> edges=new TreeSet<>(); edges.add(start);edges.add(end);
        for(Run r:section.styles) {edges.add(r.start);edges.add(r.start+r.length);}
        List<Integer> points=new ArrayList<>(edges);List<Run> result=new ArrayList<>();
        for(int i=0;i+1<points.size();i++) {
            int a=points.get(i),b=points.get(i+1),bits=at(section.styles,a);
            if(a>=start && b<=end)bits=remove ? bits&~flag : bits|flag;
            append(result,a,b-a,bits);
        }
        section.styles.clear();section.styles.addAll(result);
    }
    public static void replace(Notebook.Section section,int start,int before,int inserted) {
        int inherited=at(section.styles,before>0?start:Math.max(0,start-1));
        int removedEnd=start+before,delta=inserted-before;
        List<Run> pieces=new ArrayList<>();
        for(Run r:section.styles) {
            int end=r.start+r.length,left=Math.min(end,start),right=Math.max(r.start,removedEnd);
            if(left>r.start)pieces.add(new Run(r.start,left-r.start,r.bits));
            if(end>right)pieces.add(new Run(right+delta,end-right,r.bits));
        }
        if(inserted>0 && inherited!=0)pieces.add(new Run(start,inserted,inherited));
        pieces.sort(java.util.Comparator.comparingInt(r -> r.start));
        List<Run> result=new ArrayList<>();for(Run r:pieces)append(result,r.start,r.length,r.bits);
        section.styles.clear();section.styles.addAll(result);
    }
    public static boolean equal(List<Run> a,List<Run> b) {
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++) {Run x=a.get(i),y=b.get(i);if(x.start!=y.start || x.length!=y.length || x.bits!=y.bits)return false;}
        return true;
    }
}
