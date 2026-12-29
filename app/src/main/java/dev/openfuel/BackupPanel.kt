package dev.openfuel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlin.math.abs

import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.io.File
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.*

import android.net.Uri
import android.content.Intent
import android.os.Build
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

@Composable private fun PassInput(label:String,text:String,set:(String)->Unit) {
    OutlinedTextField(text,{if(it.length<=256)set(it)},Modifier.fillMaxWidth(),singleLine=true,
        visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
        label={Text(label)},shape=RoundedCornerShape(15.dp))
}

@Composable fun RestoreArchive(vm:DiaryModel) {
    var src by rememberSaveable {mutableStateOf<String?>(null)}
    var pass by remember {mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->
        if(uri!=null) {src=uri.toString();pass=""}
    }
    OutlinedButton({picker.launch(arrayOf("*/*"))},Modifier.fillMaxWidth(),enabled=!vm.busy) {Text("Open .ofb backup")}
    if(src!=null) {
        Note("Leave blank for an unencrypted archive. Verification happens before you confirm any changes.",size=13)
        PassInput("Backup password",pass){pass=it}
        Primary("Verify and preview",!vm.busy) {
            vm.previewVault(Uri.parse(src!!),pass.takeIf {it.isNotEmpty()}?.toCharArray())
            pass=""
        }
    }
}

@Composable fun BackupPanel(vm:DiaryModel,b:Book) {
    val app=LocalContext.current.applicationContext
    val prefs=app.archivePrefs()
    var status by remember {mutableStateOf(prefs.getString("status","Scheduling off").orEmpty())}
    var current by remember {mutableIntStateOf(prefs.getInt("interval",0))}
    DisposableEffect(prefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener {store,key->
            if(key=="status" || key=="interval") {
                status=store.getString("status","Scheduling off").orEmpty()
                current=store.getInt("interval",0)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    var screen by rememberSaveable {mutableIntStateOf(0)}
    var target by rememberSaveable {mutableStateOf<String?>(null)}
    var folder by rememberSaveable {mutableStateOf(prefs.getString("folder","").orEmpty())}
    var interval by rememberSaveable {mutableIntStateOf(prefs.getInt("interval",0))}
    var keep by rememberSaveable {mutableStateOf(prefs.getInt("keep",7).toString())}
    var photos by rememberSaveable {mutableStateOf(false)}
    var sealed by rememberSaveable {mutableStateOf(true)}
    var password by remember {mutableStateOf("")}
    var confirm by remember {mutableStateOf("")}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        if(it!=null)target=it.toString()
    }
    val directory=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {uri->
        if(uri!=null)runCatching {
            app.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            folder=uri.toString()
        }.onFailure {vm.message="This folder doesn’t allow persistent access."}
    }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    val ready=!sealed || (password.length>=10 && password==confirm)
    ToolScreen("Backup centre",vm.nav::close) {
        Choices(listOf("Export","Schedule","Restore"),screen) {
            screen=it;password="";confirm=""
            photos=it==1 && prefs.getBoolean("photos",false)
            sealed=it!=1 || current==0 || prefs.contains("wrapped")
        }
        if(screen==2) {
            AnalysisPanel("Verify a backup") {
                RestoreArchive(vm)
                Note("Use Restore from file in Settings for an older JSON backup.",size=13)
            }
        } else {
            if(screen==0) {
                AnalysisPanel("Portable archive") {
                    Note("Your diary, recipes, plans, tracking settings and supplement history in one .ofb file.")
                    OutlinedButton({pick.launch("$APP_NAME-"+LocalDate.now()+".ofb")},Modifier.fillMaxWidth()){
                        Text(if(target==null)"Choose destination" else "Change destination")
                    }
                    if(target!=null)Note("Destination selected",color=Mint,size=13)
                }
            } else {
                AnalysisPanel("Automatic backups") {
                    Note(intervals[current]+"   ·   "+status,size=13)
                    if(current>0) {
                        Note((if(prefs.contains("wrapped"))"Encrypted" else "Unencrypted")+
                            (if(prefs.getBoolean("photos",false))"  ·  Includes photos" else "  ·  Diary only"),size=13)
                        TextButton({vm.runTask("Backup failed. Check folder access and space.") {
                            try {withContext(Dispatchers.IO){scheduledCopy(app,true)};vm.message="Backup verified"}
                            catch(e:Exception){copyFailure(app);throw e}
                        }},enabled=!vm.busy){Text("Run saved schedule now")}
                    }
                    Choices(intervals,interval){interval=it}
                    if(interval!=0) {
                        OutlinedButton({directory.launch(null)},Modifier.fillMaxWidth()){Text(if(folder.isBlank())"Choose folder" else "Change folder")}
                        if(folder.isNotBlank())Note(Uri.parse(folder).lastPathSegment.orEmpty(),color=Accent,size=12)
                        Input("Copies to keep (1–30)",keep,whole=true){keep=it}
                        Note("Android controls delivery time. Only verified automatic backups created here rotate. Keep a separate copy before switching phones.",size=12)
                        if(!notificationsAllowed(app))TextButton({
                            ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }){Text("Allow failure alerts")}
                    }
                }
            }
            if(screen==0 || interval!=0) AnalysisPanel("Privacy") {
                SwitchRow("Include progress photos",photos){photos=it}
                SwitchRow("Password encryption",sealed){sealed=it}
                if(sealed) {
                    PassInput("Password",password){password=it}
                    PassInput("Confirm password",confirm){confirm=it}
                    Note("Use at least 10 characters. A forgotten password cannot be recovered.",size=12)
                    if(confirm.isNotEmpty() && password!=confirm)Note("Passwords don’t match.",color=Pink,size=13)
                    if(screen==1) Note("Automatic backups keep a password copy protected by Android Keystore on this device. Re-enter it to change the schedule.",size=12)
                } else Note("Anyone with the file can read its contents. Choose a private folder.",color=Peach,size=13)
            }
            if(screen==0) Primary("Write and verify backup",target!=null && ready && !vm.busy) {
                val key=if(sealed)password.toCharArray() else null
                val uri=Uri.parse(target!!)
                val images=photos
                vm.runTask("Backup verification failed. Keep your earlier copy and try another location.") {
                    try {
                        withContext(Dispatchers.IO){writeVerified(app,b,uri,images,key)}
                        target=null
                        vm.message="Backup saved and verified"
                    } finally {key?.fill(0.toChar());password="";confirm=""}
                }
            } else {
                val limit=keep.toIntOrNull() ?: 0
                Primary(if(interval==0)"Turn off schedule" else "Save schedule",!vm.busy && (interval==0 || (ready && folder.isNotBlank() && limit in 1..30))) {
                    val key=if(sealed && interval!=0)password.toCharArray() else null
                    val dir=folder;val rate=interval;val images=photos
                    vm.runTask("Schedule could not be saved. Check your chosen folder and device security.") {
                        try {
                            withContext(Dispatchers.IO){configureCopies(app,dir,rate,limit,images,key)}
                            vm.message="Backup schedule updated"
                        } finally {key?.fill(0.toChar());password="";confirm=""}
                    }
                }
            }
        }
    }
}
