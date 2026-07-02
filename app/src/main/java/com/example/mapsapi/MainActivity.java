package com.example.mapsapi;

import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonArrayRequest;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.slider.Slider;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback {

    private GoogleMap mapa;
    private Circle circulo;
    private List<Marker> listaMarcadores = new ArrayList<>();
    
    private EditText etLat, etLng;
    private Slider sliderRadio;
    private Spinner spCategoria, spSubcategoria;
    private TextView tvRadioLabel;
    
    private RequestQueue requestQueue;
    
    private LatLng centerPos = new LatLng(-1.0289, -79.4684);
    private double currentRadioMeters = 100.0;

    private String selectedCatId = "";
    private String selectedSubId = "";
    private boolean isAnimatedView = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etLat = findViewById(R.id.etLat);
        etLng = findViewById(R.id.etLng);
        sliderRadio = findViewById(R.id.sliderRadio);
        spCategoria = findViewById(R.id.spCategoria);
        spSubcategoria = findViewById(R.id.spSubcategoria);
        tvRadioLabel = findViewById(R.id.tvRadioLabel);

        findViewById(R.id.btnAnimar).setOnClickListener(v -> toggleAnimacion());

        requestQueue = Volley.newRequestQueue(this);

        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        setupListeners();
        cargarCategorias();
    }

    private void setupListeners() {
        sliderRadio.addOnChangeListener((slider, value, fromUser) -> {
            currentRadioMeters = value;
            if(tvRadioLabel != null) tvRadioLabel.setText("Radio: " + (int)value + "m");
            if (circulo != null) {
                circulo.setRadius(currentRadioMeters);
                filtrarMarcadoresLocales(); // Filtrado instantáneo
            }
        });

        spCategoria.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                ItemCB cat = (ItemCB) spCategoria.getSelectedItem();
                if (cat != null) {
                    selectedCatId = cat.id;
                    selectedSubId = ""; 
                    limpiarMarcadores(); // BORRAR TODO AL CAMBIAR CATEGORIA
                    if (!cat.id.isEmpty()) {
                        cargarSubcategorias(cat.id);
                    } else {
                        spSubcategoria.setAdapter(null);
                    }
                    buscarLugares(); 
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        spSubcategoria.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                ItemCB sub = (ItemCB) spSubcategoria.getSelectedItem();
                if (sub != null) {
                    selectedSubId = sub.id;
                    limpiarMarcadores(); // BORRAR TODO AL CAMBIAR SUBCATEGORIA
                    buscarLugares();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void limpiarMarcadores() {
        for (Marker m : listaMarcadores) m.remove();
        listaMarcadores.clear();
    }

    @Override
    public void onMapReady(GoogleMap googleMap) {
        mapa = googleMap;
        mapa.setMapType(GoogleMap.MAP_TYPE_NORMAL);
        mapa.getUiSettings().setZoomControlsEnabled(true);

        circulo = mapa.addCircle(new CircleOptions()
                .center(centerPos)
                .radius(currentRadioMeters)
                .strokeColor(Color.RED)
                .strokeWidth(5)
                .fillColor(0x22FF0000)
                .zIndex(0.5f));

        mapa.animateCamera(CameraUpdateFactory.newLatLngZoom(centerPos, 17.5f));

        mapa.setOnCameraMoveListener(() -> {
            LatLng pos = mapa.getCameraPosition().target;
            centerPos = pos;
            if (circulo != null) circulo.setCenter(pos);
            etLat.setText(String.format(Locale.US, "%.6f", pos.latitude));
            etLng.setText(String.format(Locale.US, "%.6f", pos.longitude));
            filtrarMarcadoresLocales();
        });

        mapa.setOnCameraIdleListener(this::buscarLugares);
        buscarLugares();
    }

    private void toggleAnimacion() {
        if (mapa == null) return;
        CameraPosition camPos = isAnimatedView ? 
            new CameraPosition.Builder().target(centerPos).zoom(17.5f).tilt(0).bearing(0).build() :
            new CameraPosition.Builder().target(centerPos).zoom(18f).tilt(60).bearing(45).build();
        isAnimatedView = !isAnimatedView;
        mapa.animateCamera(CameraUpdateFactory.newCameraPosition(camPos), 2000, null);
    }

    private void cargarCategorias() {
        String url = "http://35.153.103.86/turismo10022025/categoria/getlistadoCB";
        JsonArrayRequest request = new JsonArrayRequest(Request.Method.GET, url, null,
                response -> {
                    try {
                        List<ItemCB> lista = new ArrayList<>();
                        lista.add(new ItemCB("", "Todas las Categorías"));
                        for (int i = 0; i < response.length(); i++) {
                            JSONObject obj = response.getJSONObject(i);
                            lista.add(new ItemCB(obj.getString("id"), obj.getString("descripcion")));
                        }
                        ArrayAdapter<ItemCB> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, lista);
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                        spCategoria.setAdapter(adapter);
                    } catch (JSONException e) { Log.e("API", "Error JSON Categorias", e); }
                }, error -> Log.e("API", "Error red Categorias")
        );
        requestQueue.add(request);
    }

    private void cargarSubcategorias(String idCat) {
        String url = "http://35.153.103.86/turismo10022025/subcategoria/getlistadoCB/" + idCat;
        JsonArrayRequest request = new JsonArrayRequest(Request.Method.GET, url, null,
                response -> {
                    try {
                        List<ItemCB> lista = new ArrayList<>();
                        lista.add(new ItemCB("", "Todas las Subcategorías"));
                        for (int i = 0; i < response.length(); i++) {
                            JSONObject obj = response.getJSONObject(i);
                            lista.add(new ItemCB(obj.getString("id"), obj.getString("descripcion")));
                        }
                        ArrayAdapter<ItemCB> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, lista);
                        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                        spSubcategoria.setAdapter(adapter);
                    } catch (JSONException e) { Log.e("API", "Error JSON Subcategorias", e); }
                }, error -> Log.e("API", "Error red Subcategorias")
        );
        requestQueue.add(request);
    }

    private void buscarLugares() {
        if (mapa == null) return;
        double radioKm = currentRadioMeters / 1000.0;
        StringBuilder urlBuilder = new StringBuilder();
        urlBuilder.append(String.format(Locale.US, "http://35.153.103.86/turismo10022025/lugar_turistico/json_getlistadoMapa?lat=%.6f&lng=%.6f&radio=%.2f",
                centerPos.latitude, centerPos.longitude, radioKm));

        if (!selectedCatId.isEmpty()) urlBuilder.append("&id_categoria=").append(selectedCatId);
        if (!selectedSubId.isEmpty()) urlBuilder.append("&id_subcategoria=").append(selectedSubId);

        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET, urlBuilder.toString(), null,
                response -> {
                    limpiarMarcadores(); // LIMPIAR ANTES DE MOSTRAR NUEVOS
                    try {
                        JSONArray data = response.getJSONArray("data");
                        for (int i = 0; i < data.length(); i++) {
                            JSONObject spot = data.getJSONObject(i);
                            double lat = spot.optDouble("lat", spot.optDouble("latitud", 0));
                            double lng = spot.optDouble("lng", spot.optDouble("longitud", 0));
                            if (lat != 0) {
                                Marker m = mapa.addMarker(new MarkerOptions()
                                        .position(new LatLng(lat, lng))
                                        .title(spot.optString("nombre", "Lugar")));
                                if (m != null) {
                                    m.setTag(spot); // Guardar JSON para filtrar localmente también
                                    listaMarcadores.add(m);
                                }
                            }
                        }
                        filtrarMarcadoresLocales();
                    } catch (JSONException e) { Log.e("API", "Error JSON Lugares", e); }
                }, error -> Log.e("API", "Error red Lugares")
        );
        requestQueue.add(request);
    }

    private void filtrarMarcadoresLocales() {
        float[] results = new float[1];
        for (Marker m : listaMarcadores) {
            JSONObject spot = (JSONObject) m.getTag();
            boolean visible = false;
            try {
                Location.distanceBetween(centerPos.latitude, centerPos.longitude, m.getPosition().latitude, m.getPosition().longitude, results);
                boolean enRango = results[0] <= currentRadioMeters;
                // Doble chequeo por ID para que sea infalible
                String catId = spot.optString("categoria_id", "");
                String subId = spot.optString("subcategoria_id", "");
                boolean cumpleCat = selectedCatId.isEmpty() || catId.equals(selectedCatId);
                boolean cumpleSub = selectedSubId.isEmpty() || subId.equals(selectedSubId);
                visible = enRango && cumpleCat && cumpleSub;
            } catch (Exception ignored) {}
            m.setVisible(visible);
            if (visible) m.showInfoWindow();
        }
    }

    private static class ItemCB {
        String id;
        String nombre;
        ItemCB(String id, String nombre) { this.id = id; this.nombre = nombre; }
        @Override public String toString() { return nombre; }
    }
}
