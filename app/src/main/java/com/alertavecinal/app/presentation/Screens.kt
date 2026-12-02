package com.alertavecinal.app.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.alertavecinal.app.domain.*
import com.alertavecinal.app.data.HybridIncidentRepository
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlinx.coroutines.CancellationException
import com.alertavecinal.app.data.compressPhoto
import org.koin.androidx.compose.koinViewModel
import org.osmdroid.views.MapView
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import android.graphics.drawable.GradientDrawable
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun AlertaScreen(vm: MainViewModel = koinViewModel()) {
    val uid by vm.user.collectAsStateWithLifecycle(); val prefs by vm.preferences.collectAsStateWithLifecycle(); val reports by vm.reports.collectAsStateWithLifecycle(); val center by vm.center.collectAsStateWithLifecycle(); val state by vm.state.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf("Mapa") }; var selected by rememberSaveable { mutableStateOf("") }
    val context=LocalContext.current
    val locationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result -> if(result.values.any { it }) vm.locate() else vm.error("Permiso de ubicación denegado") }
    fun locate() { if (ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) vm.locate() else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)) }
    LaunchedEffect(uid) { if(uid!=null) locate() else page="Mapa" }
    MaterialTheme(colorScheme=if(prefs.dark) darkColorScheme(primary=Color(0xFF79DCC8)) else lightColorScheme(primary=Color(0xFF006B5E),secondary=Color(0xFF48655F),surface=Color(0xFFF6FAF8))) {
        val snack=remember { SnackbarHostState() }
        LaunchedEffect(state) { when(val s=state) { is UiState.Success -> { snack.showSnackbar(s.message); vm.clear() }; is UiState.Error -> { snack.showSnackbar(s.message); vm.clear() }; else -> {} } }
        Scaffold(topBar={ TopAppBar(title={ Column { Text("AlertaVecinal"); Text("Tu comunidad, en acción",style=MaterialTheme.typography.labelSmall) } },actions={ if(uid!=null) TextButton(onClick={vm.logout()}){Text("Salir")} }) }, snackbarHost={SnackbarHost(snack)},bottomBar={ if(uid!=null) NavigationBar { listOf("Mapa","Nuevo","Ajustes").forEach { tab -> NavigationBarItem(selected=page==tab,onClick={page=tab},icon={Text(when(tab){"Mapa"->"⌖";"Nuevo"->"＋";else->"⚙"})},label={Text(tab)}) } } }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().padding(horizontal=16.dp)) {
                if(state==UiState.Busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(uid==null) Login(vm) else when(page) {
                    "Mapa" -> { Text("Incidencias cercanas",style=MaterialTheme.typography.headlineSmall); Row(verticalAlignment=Alignment.CenterVertically){Text("${reports.size} reportes · ${prefs.radiusKm} km",Modifier.weight(1f)); TextButton(onClick={locate()}){Text("Mi ubicación")}}; if(center!=null) IncidentMap(reports,center!!,Modifier.fillMaxWidth().weight(1f)){selected=it;page="Detalle"} else Text("Permite el acceso a tu ubicación para cargar el mapa."); LazyColumn(Modifier.weight(1f)){items(reports,key={it.id}){ item -> ElevatedCard(onClick={selected=item.id;page="Detalle"},modifier=Modifier.fillMaxWidth().padding(vertical=5.dp)){Column(Modifier.padding(12.dp)){Text(item.title,style=MaterialTheme.typography.titleMedium);Text("${item.category.label} · ${item.status.label} · ${item.votes} votos"); if(item.pending) Text("Pendiente de sincronizar",color=MaterialTheme.colorScheme.primary)}}}} }
                    "Nuevo" -> NewReport(vm,center,{locate()}) {page="Mapa"}
                    "Ajustes" -> Settings(prefs,vm)
                    "Detalle" -> { val item=reports.firstOrNull{it.id==selected}; TextButton(onClick={page="Mapa"}){Text("‹ Volver")}; if(item!=null) Detail(item,uid!!,vm) else Text("Reporte fuera del filtro actual") }
                }
            }
        }
    }
}
@Composable fun Login(vm:MainViewModel) {
    var email by rememberSaveable { mutableStateOf("") }; var pass by remember { mutableStateOf("") }; var register by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top=28.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text(if(register) "Crea tu cuenta" else "Bienvenido",style=MaterialTheme.typography.headlineLarge); Text("Reporta, confirma y mejora tu entorno.")
        OutlinedTextField(email,{email=it},label={Text("Correo electrónico")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(pass,{pass=it},label={Text("Contraseña (mínimo 6 caracteres)")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth())
        Button(onClick={vm.login(email,pass,register)},enabled=email.contains("@")&&pass.length>=6,modifier=Modifier.fillMaxWidth()){Text(if(register) "Registrarme" else "Iniciar sesión")}
        TextButton(onClick={register=!register}){Text(if(register) "Ya tengo cuenta" else "Crear una cuenta")}
        Text("Conexión en la nube · Supabase",style=MaterialTheme.typography.labelMedium)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun NewReport(vm:MainViewModel,center:Coordinates?,locate:()->Unit,onSaved:()->Unit) {
    var title by rememberSaveable{mutableStateOf("")};var description by rememberSaveable{mutableStateOf("")};var category by rememberSaveable{mutableStateOf(Category.BACHE)};var photo by rememberSaveable{mutableStateOf("")};var cameraUri by rememberSaveable{mutableStateOf("")};var expanded by remember{mutableStateOf(false)}
    val ctx=LocalContext.current;val scope=rememberCoroutineScope()
    fun process(uri:android.net.Uri){scope.launch {try{val old=photo;photo=compressPhoto(ctx,uri);if(old.isNotBlank())File(old).delete()}catch(e:Exception){vm.error(e.localizedMessage?:"No se pudo leer la fotografía")}}}
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){it?.let{process(it)}}
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ok->if(ok&&cameraUri.isNotBlank())process(android.net.Uri.parse(cameraUri))}
    fun openCamera(){try{val dir=File(ctx.cacheDir,"camera");dir.mkdirs();val f=File.createTempFile("photo_",".jpg",dir);val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".files",f);cameraUri=uri.toString();camera.launch(uri)}catch(e:Exception){vm.error("Cámara no disponible")}}
    val cameraPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->if(ok)openCamera()else vm.error("Permiso de cámara denegado")}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Nuevo reporte",style=MaterialTheme.typography.headlineSmall)
        OutlinedTextField(title,{title=it},label={Text("Título")},modifier=Modifier.fillMaxWidth());OutlinedTextField(description,{description=it},label={Text("Descripción")},minLines=3,modifier=Modifier.fillMaxWidth())
        Box{OutlinedButton(onClick={expanded=true}){Text("Categoría: ${category.label} ▾")};DropdownMenu(expanded,{expanded=false}){Category.entries.forEach{c->DropdownMenuItem(text={Text(c.label)},onClick={category=c;expanded=false})}}}
        Text(center?.let{"GPS: %.5f, %.5f".format(it.latitude,it.longitude)}?:"Ubicación no disponible");OutlinedButton(onClick=locate){Text("Actualizar GPS")}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={if(ContextCompat.checkSelfPermission(ctx,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)openCamera()else cameraPermission.launch(Manifest.permission.CAMERA)}){Text("Cámara")};OutlinedButton(onClick={gallery.launch("image/*")}){Text("Galería")}}
        if(photo.isNotBlank())AsyncImage(model=File(photo),contentDescription="Evidencia",modifier=Modifier.fillMaxWidth().height(160.dp))
        val state by vm.state.collectAsStateWithLifecycle()
        Button(onClick={vm.create(title,description,category,photo,onSaved)},enabled=center!=null&&photo.isNotBlank()&&state!=UiState.Busy,modifier=Modifier.fillMaxWidth()){Text("Publicar reporte")}
        Text("Se guarda localmente antes de enviarse a la nube.",style=MaterialTheme.typography.labelMedium)
    }
}
@Composable fun Settings(prefs:UserPreferences,vm:MainViewModel){
    var radius by remember(prefs){mutableStateOf(prefs.radiusKm.toFloat())};var cats by remember(prefs){mutableStateOf(prefs.categories)};var dark by remember(prefs){mutableStateOf(prefs.dark)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())){Text("Ajustes",style=MaterialTheme.typography.headlineSmall);Spacer(Modifier.height(16.dp));Text("Radio de búsqueda: ${radius.toInt()} km");Slider(radius,{radius=it},valueRange=1f..50f,steps=48);Text("Categorías visibles");Category.entries.forEach{c->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(c in cats,{checked->cats=if(checked)cats+c else cats-c});Text(c.label)}};Row(verticalAlignment=Alignment.CenterVertically){Text("Tema oscuro",Modifier.weight(1f));Switch(dark,{dark=it})};Button(onClick={vm.save(UserPreferences(radius.toInt(),cats,dark))},modifier=Modifier.fillMaxWidth()){Text("Guardar preferencias")}}
}
@Composable fun Detail(item:IncidentReport,uid:String,vm:MainViewModel){Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){Text(item.title,style=MaterialTheme.typography.headlineSmall);Text("${item.category.label} · ${item.status.label}");PrivateEvidence(item,uid);Text(item.description);Text("Coordenadas: ${item.coordinates.latitude}, ${item.coordinates.longitude}");Text("${item.votes} confirmaciones");Button(onClick={vm.vote(item.id)},enabled=!item.pending){Text("Confirmar incidencia")};if(uid==item.authorId&&!item.pending){Text("Actualizar seguimiento");Status.entries.forEach{s->OutlinedButton(onClick={vm.status(item.id,s)},enabled=s!=item.status){Text(s.label)}}};if(item.pending)Text("Pendiente de sincronización")}}
@Composable fun IncidentMap(items:List<IncidentReport>,center:Coordinates,modifier:Modifier,onSelect:(String)->Unit){
    val ctx=LocalContext.current;val map=remember{MapView(ctx).apply{setTileSource(TileSourceFactory.MAPNIK);setMultiTouchControls(true);controller.setZoom(14.0)}}
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(map,lifecycle){val observer=androidx.lifecycle.LifecycleEventObserver{_,event->when(event){androidx.lifecycle.Lifecycle.Event.ON_RESUME->map.onResume();androidx.lifecycle.Lifecycle.Event.ON_PAUSE->map.onPause();else->Unit}};lifecycle.addObserver(observer);map.onResume();onDispose{lifecycle.removeObserver(observer);map.onPause();map.onDetach()}}
    LaunchedEffect(center){map.controller.setCenter(GeoPoint(center.latitude,center.longitude))}
    AndroidView(factory={map},modifier=modifier,update={view->view.overlays.clear();items.forEach{item->val marker=Marker(view);marker.position=GeoPoint(item.coordinates.latitude,item.coordinates.longitude);marker.title=item.title;marker.snippet="${item.category.label} · ${item.status.label}";val fill=when(item.category){Category.BACHE->0xFFB45309;Category.AGUA->0xFF1565C0;Category.BASURA->0xFF6D4C41;Category.LUZ->0xFF7B1FA2;Category.OTRO->0xFF455A64};marker.icon=GradientDrawable().apply{shape=GradientDrawable.OVAL;setColor(fill.toInt());setStroke(6,when(item.status){Status.PENDIENTE->0xFFFFC107;Status.REVISION->0xFFFFFFFF;Status.RESUELTO->0xFF00E676}.toInt());setSize(32,32)};marker.setAnchor(Marker.ANCHOR_CENTER,Marker.ANCHOR_CENTER);marker.setOnMarkerClickListener{_,_->onSelect(item.id);true};view.overlays.add(marker)};view.invalidate()})
    Text("© OpenStreetMap contributors · color: categoría, borde: estado",style=MaterialTheme.typography.labelSmall)
}

// El bucket es privado: se descarga con el JWT del usuario y no se publican URLs.
private class EvidenceAccess : KoinComponent {
    val repo: HybridIncidentRepository by inject()
}
@Composable private fun PrivateEvidence(item: IncidentReport, uid: String) {
    val repo = remember { EvidenceAccess().repo }
    var attempt by remember(item.id,uid) { mutableStateOf(0) }
    val file by produceState<File?>(null, item.photo, item.pending, uid, attempt) {
        value = null
        value = try {
            if (item.pending) File(item.photo).takeIf { it.isFile }
            else repo.photoFile(item.photo,uid)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
    if (file != null) AsyncImage(model=file,contentDescription="Evidencia",modifier=Modifier.fillMaxWidth().height(220.dp))
    else TextButton(onClick={attempt++}) { Text("Cargar fotografía / Reintentar") }
}
