package com.wardiyati.plus
import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * FIX: one permission at a time, each with its own screen.
 * Old bug: exact-alarm + battery were opened with plain startActivity() and the flow
 * auto-advanced in onResume() even if the user pressed Back without granting —
 * so it LOOKED like "no permission opened" / "nothing happened".
 * Now:
 *  - Step 1 Notifications: runtime dialog via launcher.
 *  - Step 2 Exact Alarm: Settings screen via StartActivityForResult launcher. On return we
 *    RE-CHECK canScheduleExactAlarms() — if still off, we STAY on this step, no auto-skip.
 *  - Step 3 Battery: Settings screen via launcher. On return we RE-CHECK
 *    isIgnoringBatteryOptimizations() — if still on, we STAY on this step.
 *  - A visible progress line shows "step X of 3" + what to do on the Settings screen.
 */
class PermissionActivity: AppCompatActivity(){
  private var step = 0
  private lateinit var status: TextView
  private lateinit var progress: TextView
  private lateinit var btn: Button

  private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()){
    // Even if denied, move on — notifications are not blocking. Exact alarm IS blocking.
    status.text = if(it) "تم: إذن الإشعارات ✓" else "تم تخطي إذن الإشعارات (التنبيهات الصوتية ستعمل)"
    step = 1; showStep()
  }
  private val exactAlarmLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()){
    val am = getSystemService(AlarmManager::class.java)
    if(Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()){
      status.text = "تم: إذن المنبّه الدقيق ✓"; step = 2; showStep()
    } else {
      status.text = "لسه إذن المنبّه الدقيق ما اتفعّلش — اضغط (افتح إعداد المنبّه الدقيق) وفعّله، وبعدين ارجع هنا."
      showStep()
    }
  }
  private val batteryLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()){
    val pm = getSystemService(PowerManager::class.java)
    if(pm.isIgnoringBatteryOptimizations(packageName)){
      status.text = "تم: تجاوز تحسين البطارية ✓"; goMain()
    } else {
      status.text = "لسه تحسين البطارية شغال — اضغط (افتح إعداد البطارية) واختر (عدم التحسين)، وبعدين ارجع هنا."
      showStep()
    }
  }

  override fun onCreate(b:Bundle?){
    super.onCreate(b)
    val layout = LinearLayout(this).apply{ orientation = LinearLayout.VERTICAL; setPadding(48,96,48,48) }
    val title = TextView(this).apply{ text = "الورديات بلس\nقبل ما نبدأ..."; textSize = 22f }
    val desc = TextView(this).apply{ text = "التطبيق محتاج 3 أذونات عشان التنبيهات ترن في معادها حتى لو الهاتف في وضع الخمول:\n\n1) الإشعارات\n2) المنبّه الدقيق (Exact Alarms)\n3) تجاوز تحسين البطارية\n\nهنطلبهم واحد واحد — كل إذن هيفتح شاشته لوحده.\n\nتنبيه الصلاة على النبي ﷺ: صوت فقط — بدون أي إشعار."; textSize = 16f }
    progress = TextView(this).apply{ text = "الخطوة 1 من 3"; textSize = 16f }
    status = TextView(this).apply{ text = "اضغط (ابدأ) عشان نطلب أول إذن."; textSize = 16f }
    btn = Button(this).apply{ text = "ابدأ — اطلب إذن الإشعارات"; setOnClickListener{ doStep() } }
    val skip = Button(this).apply{ text = "تخطي والدخول"; setOnClickListener{ goMain() } }
    layout.addView(title); layout.addView(desc); layout.addView(progress); layout.addView(status); layout.addView(btn); layout.addView(skip)
    setContentView(layout)
  }

  private fun showStep(){
    when(step){
      0 -> { progress.text = "الخطوة 1 من 3: الإشعارات"; btn.text = "اطلب إذن الإشعارات" }
      1 -> { progress.text = "الخطوة 2 من 3: المنبّه الدقيق"; btn.text = "افتح إعداد المنبّه الدقيق" }
      2 -> { progress.text = "الخطوة 3 من 3: تجاوز تحسين البطارية"; btn.text = "افتح إعداد البطارية" }
    }
  }
  private fun doStep(){
    when(step){
      0 -> {
        if(Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED){
          notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else { status.text = "تم: إذن الإشعارات ✓"; step = 1; showStep() }
      }
      1 -> {
        if(Build.VERSION.SDK_INT >= 31){
          val am = getSystemService(AlarmManager::class.java)
          if(!am.canScheduleExactAlarms()){
            Toast.makeText(this, "فعّل: السماح بالتنبيهات الدقيقة", Toast.LENGTH_LONG).show()
            exactAlarmLauncher.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply{ data = Uri.parse("package:$packageName") })
            return
          }
        }
        status.text = "تم: إذن المنبّه الدقيق ✓"; step = 2; showStep()
      }
      2 -> {
        val pm = getSystemService(PowerManager::class.java)
        if(!pm.isIgnoringBatteryOptimizations(packageName)){
          Toast.makeText(this, "اختر: عدم التحسين (No restrictions)", Toast.LENGTH_LONG).show()
          batteryLauncher.launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply{ data = Uri.parse("package:$packageName") })
          return
        }
        goMain()
      }
    }
  }
  private fun goMain(){ startActivity(Intent(this, MainActivity::class.java)); finish() }
}
