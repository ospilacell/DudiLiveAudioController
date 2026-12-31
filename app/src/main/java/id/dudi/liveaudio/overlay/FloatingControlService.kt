package id.dudi.liveaudio.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction

class FloatingControlService:Service(){
 private lateinit var wm:WindowManager; private lateinit var lp:WindowManager.LayoutParams; private var panel:View?=null
 override fun onBind(intent:Intent?):IBinder?=null
 override fun onCreate(){super.onCreate(); if(!Settings.canDrawOverlays(this)){stopSelf();return}; wm=getSystemService(WINDOW_SERVICE) as WindowManager
  lp=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,if(Build.VERSION.SDK_INT>=26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.START;x=18;y=180}
  val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(10,8,10,8);background=GradientDrawable().apply{setColor(Color.argb(235,25,28,36));cornerRadius=22f;setStroke(1,Color.GRAY)}}
  val head=TextView(this).apply{text="Dudi Audio  ⋮  (geser)";setTextColor(Color.WHITE);textSize=13f;setPadding(8,8,8,10)}; head.setOnTouchListener(Drag());box.addView(head)
  val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  listOf("▶" to MediaAction.PLAY,"Ⅱ" to MediaAction.PAUSE,"⏮" to MediaAction.PREVIOUS,"⏭" to MediaAction.NEXT,"■" to MediaAction.STOP).forEach{(label,action)->row.addView(Button(this@FloatingControlService).apply{text=label;textSize=12f;minWidth=40;setPadding(1,0,1,0);setOnClickListener{ActiveMedia.control(action)}})}
  box.addView(row);box.addView(TextView(this).apply{text="Tutup overlay";setTextColor(Color.LTGRAY);gravity=Gravity.CENTER;setPadding(8,8,8,4);setOnClickListener{stopSelf()}})
  panel=box;wm.addView(box,lp)
 }
 override fun onDestroy(){panel?.let{runCatching{wm.removeView(it)}};panel=null;super.onDestroy()}
 private inner class Drag:View.OnTouchListener{var x=0;var y=0;var rx=0f;var ry=0f;override fun onTouch(v:View,e:MotionEvent):Boolean{when(e.action){MotionEvent.ACTION_DOWN->{x=lp.x;y=lp.y;rx=e.rawX;ry=e.rawY;return true};MotionEvent.ACTION_MOVE->{lp.x=x+(e.rawX-rx).toInt();lp.y=y+(e.rawY-ry).toInt();panel?.let{wm.updateViewLayout(it,lp)};return true}};return e.action==MotionEvent.ACTION_UP}}
}
