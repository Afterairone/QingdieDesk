package cn.afterair.desk;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.*;
public class DeskTile extends TileService {
 public void onStartListening(){
   Tile tile=getQsTile();if(tile==null)return;
   tile.setState(Bar.running!=null&&!Bar.running.small?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
   tile.updateTile();
 }
 public void onClick(){
   if(isLocked()){unlockAndRun(this::open);return;}open();
 }
 private void open(){
   Intent i=new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   i.putExtra("expand",Bar.allowed()||Link.alive());
   if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,31,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
   else startActivityAndCollapse(i);
 }
}
