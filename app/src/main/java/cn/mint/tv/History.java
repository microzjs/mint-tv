package cn.mint.tv;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

final class History extends SQLiteOpenHelper {
    History(Context c){super(c,"guide.db",null,1);}
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE guide(channel TEXT, start INTEGER, stop INTEGER, title TEXT, PRIMARY KEY(channel,start))");
    }
    public void onUpgrade(SQLiteDatabase db,int a,int b){}
    void save(List<Object[]> rows,long now){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            db.delete("guide","stop<=?",new String[]{Long.toString(now-Archive.WEEK)});
            for(Object[] row:rows)db.execSQL("INSERT OR REPLACE INTO guide VALUES(?,?,?,?)",row);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    EpgParser.Entry at(String name,long time){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT start,stop,title FROM guide WHERE channel=? AND start<=? AND stop>? ORDER BY start DESC LIMIT 1",
              new String[]{Playlist.key(name),Long.toString(time),Long.toString(time)})){
            return c.moveToFirst()?new EpgParser.Entry(c.getLong(0),c.getLong(1),c.getString(2)):null;
        }
    }
    List<EpgParser.Entry> day(String channel,long midnight,long now){
        List<EpgParser.Entry> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT start,stop,title FROM guide WHERE channel=? AND start>=? AND start<? ORDER BY start DESC LIMIT 500",
          new String[]{Playlist.key(channel),Long.toString(Math.max(midnight,now-Archive.WEEK)),Long.toString(Math.min(now,midnight+Archive.DAY))})){
            while(c.moveToNext())list.add(new EpgParser.Entry(c.getLong(0),c.getLong(1),c.getString(2)));
        }
        return list;
    }
}