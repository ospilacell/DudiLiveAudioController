package id.dudi.liveaudio

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import id.dudi.liveaudio.media.ActiveMedia
import id.dudi.liveaudio.media.MediaAction
import id.dudi.liveaudio.overlay.FloatingControlService

class MainActivity:Activity(){
 private lateinit var status:TextView; private lateinit var players:Spinner
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.TOP;setPadding(24,28,24,24)}
  root.addView(TextView(this).apply{text="Dudi LIVE Audio Controller";textSize=22f})
  root.addView(TextView(this).apply{text="Panel pendamping StreamingIn • YouTube Music / media session";textSize=13f})
  root.addView(TextView(this).apply{text="PRIVASI: Akses Notification Listener dipakai untuk mendeteksi sesi media aktif agar tombol Play/Pause/Next/Previous/Stop berfungsi. Kode aplikasi saat ini tidak memiliki izin INTERNET dan tidak mengirim isi notifikasi ke server. Izin overlay hanya dipakai untuk menampilkan panel kontrol.";textSize=12f;setPadding(0,16,0,12)})
  status=TextView(this).apply{setPadding(0,20,0,12)};root.addView(status)
  root.addView(Button(this).apply{text="Aktifkan akses Media Session";setOnClickListener{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}})
  players=Spinner(this);root.addView(players)
  root.addView(Button(this).apply{text="Muat ulang pemutar";setOnClickListener{refresh()}})
  root.addView(Button(this).apply{text="Izinkan tampil di atas aplikasi";setOnClickListener{startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))}})
  root.addView(Button(this).apply{text="Tampilkan Floating Overlay";setOnClickListener{if(Settings.canDrawOverlays(this@MainActivity))startService(Intent(this@MainActivity,FloatingControlService::class.java)) else status.text="Aktifkan izin overlay terlebih dahulu."}})
  listOf("Play" to MediaAction.PLAY,"Pause" to MediaAction.PAUSE,"Previous" to MediaAction.PREVIOUS,"Next" to MediaAction.NEXT,"Stop" to MediaAction.STOP).forEach{(label,action)->root.addView(Button(this).apply{text=label;setOnClickListener{ActiveMedia.selectedPackage=players.selectedItem?.toString()?.substringBefore(" — ");status.text="${label}: ${ActiveMedia.control(action)}"}})}
  setContentView(root);refresh()
 }
 private fun refresh(){val list=ActiveMedia.players();val labels=list.map{"${it.packageName} — ${it.title}"};players.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,labels);if(list.isNotEmpty()){val i=list.indexOfFirst{it.packageName==ActiveMedia.selectedPackage};players.setSelection(if(i>=0)i else 0);ActiveMedia.selectedPackage=list.getOrNull(if(i>=0)i else 0)?.packageName};status.text=if(list.isEmpty())"Belum ada sesi media aktif. Buka pemutar dan aktifkan akses notifikasi." else "Sesi media terdeteksi: ${list.size}"}
}
