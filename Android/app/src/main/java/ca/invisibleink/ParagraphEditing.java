package ca.invisibleink;

import java.util.ArrayList;
import java.util.List;

/** One undoable paragraph action using normal edits to preserve ink destinations. */
public final class ParagraphEditing {
    public static int[] apply(Notebook.Section section,int start,int end,String action,long when) {
        if(start<0 || end<start || end>section.text.length())throw new IllegalArgumentException("Invalid selection");
        String text=section.text;int first=text.lastIndexOf('\n',Math.max(-1,start-1))+1;
        int last=(end>start && text.charAt(end-1)=='\n')?end-1:end;
        int finish=text.indexOf('\n',last);if(finish<0)finish=text.length();
        List<Integer> lines=new ArrayList<>(); lines.add(first);
        for(int at=first;at<finish;at++)if(text.charAt(at)=='\n')lines.add(at+1);
        boolean remove=true;
        if(action.equals("bullet") || action.equals("number"))for(int at:lines)
            if(prefix(text,at,action)==0)remove=false;
        int delta=0;
        for(int i=lines.size()-1;i>=0;i--) {
            int at=lines.get(i),count=0;String insert="";
            if(action.equals("indent"))insert="  ";
            else if(action.equals("outdent")) {
                while(count<2 && at+count<text.length() && text.charAt(at+count)==' ')count++;
                if(count==0 && at<text.length() && text.charAt(at)=='\t')count=1;
            } else {
                count=prefix(text,at,action);
                if(!remove)insert=action.equals("bullet")?"• ":(i+1)+". ";
            }
            if(count!=0 || !insert.isEmpty()) {section.replace(at,count,insert,when);delta+=insert.length()-count;}
        }
        return new int[]{first,Math.max(first,finish+delta)};
    }
    private static int prefix(String text,int at,String action) {
        if(action.equals("bullet"))return text.startsWith("• ",at)?2:0;
        java.util.regex.Matcher match=java.util.regex.Pattern.compile("[0-9]+\\. ").matcher(text);
        match.region(at,text.length());return match.lookingAt()?match.end()-at:0;
    }
}
