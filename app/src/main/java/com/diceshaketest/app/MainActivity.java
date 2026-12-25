package com.diceshaketest.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends ComponentActivity {
    private static final int CAMERA_REQUEST = 41;
    private PreviewView previewView;
    private TextView status, motion, prediction, probabilities, history;
    private Button startButton, recordButton;
    private EditText actualResult;
    private ExecutorService cameraExecutor;
    private volatile boolean measuring = false;
    private volatile long startedAt = 0;
    private byte[] previousFrame;
    private double motionTotal = 0;
    private int motionSamples = 0;
    private double latestMotion = 0;
    private int lastGuess = 0;
    private final java.util.Random random = new java.util.Random();

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraExecutor = Executors.newSingleThreadExecutor();
        buildInterface();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera();
        else ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, CAMERA_REQUEST);
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
    private TextView label(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); t.setGravity(Gravity.CENTER); return t;
    }
    private void buildInterface() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(18),dp(18),dp(18),dp(18)); root.setBackgroundColor(Color.rgb(12,16,28));
        TextView title = label("DICE SHAKE TEST", 25, Color.WHITE); title.setTypeface(null, 1); root.addView(title, new LinearLayout.LayoutParams(-1, dp(44)));
        TextView sub = label("CAMERA MOTION ANALYSER  •  EXPERIMENTAL", 11, Color.rgb(140,170,210)); root.addView(sub, new LinearLayout.LayoutParams(-1,dp(28)));
        previewView = new PreviewView(this); previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE); previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        LinearLayout.LayoutParams cameraParams = new LinearLayout.LayoutParams(-1,0,1f); cameraParams.topMargin=dp(10); cameraParams.bottomMargin=dp(12); root.addView(previewView,cameraParams);
        status = label("Camera starting…", 14, Color.WHITE); root.addView(status,new LinearLayout.LayoutParams(-1,dp(32)));
        startButton = new Button(this); startButton.setText("START 5-SECOND SHAKE TEST"); root.addView(startButton,new LinearLayout.LayoutParams(-1,dp(54)));
        startButton.setOnClickListener(v -> startMeasurement());
        motion = label("Movement intensity: —", 14, Color.rgb(190,205,225)); root.addView(motion,new LinearLayout.LayoutParams(-1,dp(36)));
        prediction = label("—", 48, Color.rgb(100,220,170)); prediction.setTypeface(null,1); root.addView(prediction,new LinearLayout.LayoutParams(-1,dp(72)));
        probabilities = label("Each face baseline: 16.7%", 13, Color.WHITE); root.addView(probabilities,new LinearLayout.LayoutParams(-1,dp(34)));
        TextView note = label("A hidden die cannot be read through an opaque cup. This app measures visible motion and gives an entertainment-only random guess; it does not predict the actual face.", 11, Color.rgb(175,185,205)); root.addView(note,new LinearLayout.LayoutParams(-1,dp(62)));
        actualResult = new EditText(this); actualResult.setSingleLine(true); actualResult.setHint("Enter actual face (1–6) after lifting cup"); actualResult.setHintTextColor(Color.GRAY); actualResult.setTextColor(Color.WHITE); actualResult.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); actualResult.setEnabled(false); root.addView(actualResult,new LinearLayout.LayoutParams(-1,dp(48)));
        recordButton = new Button(this); recordButton.setText("RECORD ACTUAL RESULT"); recordButton.setEnabled(false); root.addView(recordButton,new LinearLayout.LayoutParams(-1,dp(48)));
        recordButton.setOnClickListener(v -> recordActualResult());
        history = label("Tests completed: 0 • Correct guesses: 0", 12, Color.rgb(130,155,190)); root.addView(history,new LinearLayout.LayoutParams(-1,dp(26)));
        setContentView(root);
        startButton.setEnabled(false);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build(); preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder().setTargetResolution(new Size(480,360)).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(cameraExecutor, this::analyseFrame);
                provider.unbindAll(); provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
                runOnUiThread(() -> { status.setText("Camera ready • Point at the cup"); startButton.setEnabled(true); });
            } catch (Exception e) { runOnUiThread(() -> status.setText("Camera error: " + e.getMessage())); }
        }, ContextCompat.getMainExecutor(this));
    }

    private void analyseFrame(ImageProxy image) {
        try {
            if (!measuring) return;
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            int w=image.getWidth(), h=image.getHeight();
            byte[] current = new byte[100]; int k=0;
            for (int y=0;y<10;y++) for(int x=0;x<10;x++) { int index=Math.min(buffer.limit()-1, (y*h/10)*image.getPlanes()[0].getRowStride()+(x*w/10)); current[k++]=buffer.get(index); }
            if(previousFrame!=null) {
                int sum=0; for(int i=0;i<current.length;i++) sum += Math.abs((current[i]&255)-(previousFrame[i]&255));
                latestMotion = sum/(double)current.length; motionTotal += latestMotion; motionSamples++;
            }
            previousFrame=current;
            if(System.currentTimeMillis()-startedAt>=5000) finishMeasurement();
        } catch(Exception ignored) { } finally { image.close(); }
    }

    private void startMeasurement() {
        if(measuring) return;
        measuring=true; startedAt=System.currentTimeMillis(); previousFrame=null; motionTotal=0; motionSamples=0; latestMotion=0;
        startButton.setEnabled(false); startButton.setText("ANALYSING…"); status.setText("Shake the cup in view of the camera for 5 seconds"); prediction.setText("…");
    }
    private void finishMeasurement() {
        if(!measuring) return; measuring=false;
        final double avg = motionSamples==0?0:motionTotal/motionSamples;
        final int guess = random.nextInt(6)+1; lastGuess=guess;
        runOnUiThread(() -> {
            motion.setText(String.format(Locale.US,"Movement intensity: %.1f / 255",avg));
            prediction.setText("GUESS: " + guess);
            probabilities.setText("1  16.7%   2  16.7%   3  16.7%\n4  16.7%   5  16.7%   6  16.7%");
            status.setText("Test complete • Guess is random, not evidence-based");
            int count=getPreferences(0).getInt("count",0)+1; getPreferences(0).edit().putInt("count",count).apply();
            history.setText("Tests completed: " + count + "  •  Correct guesses: " + getPreferences(0).getInt("correct",0));
            actualResult.setText(""); actualResult.setEnabled(true); recordButton.setEnabled(true);
            startButton.setText("START ANOTHER TEST"); startButton.setEnabled(true);
        });
    }

    private void recordActualResult() {
        String value = actualResult.getText().toString().trim();
        if (!value.matches("[1-6]")) { Toast.makeText(this, "Enter a number from 1 to 6", Toast.LENGTH_SHORT).show(); return; }
        int actual = Integer.parseInt(value);
        int recorded = getPreferences(0).getInt("recorded",0)+1;
        int correct = getPreferences(0).getInt("correct",0)+(actual==lastGuess?1:0);
        getPreferences(0).edit().putInt("recorded",recorded).putInt("correct",correct).apply();
        history.setText("Tests: " + getPreferences(0).getInt("count",0) + " • Recorded: " + recorded + " • Correct: " + correct);
        status.setText(actual==lastGuess ? "Recorded: guess matched (chance result)" : "Recorded: guess did not match");
        actualResult.setEnabled(false); recordButton.setEnabled(false);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==CAMERA_REQUEST && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) startCamera();
        else status.setText("Camera permission is required to use this app.");
    }
    @Override protected void onDestroy() { super.onDestroy(); if(cameraExecutor!=null) cameraExecutor.shutdown(); }
}
