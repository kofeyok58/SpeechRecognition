package com.example.speechrecognition;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    // UI элементы экрана
    private EditText etResult;
    private ImageButton btnMic;
    private MaterialButton btnContinue, btnStop;
    private TextView tvStatus;
    private View flMicContainer;
    private TextInputLayout tilResult;

    // Хендлер для работы с иконкой копирования
    private final Handler iconHandler = new Handler(Looper.getMainLooper());

    // Компоненты для работы с голосом
    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;

    // Состояния работы приложения
    private boolean isListening = false;
    private boolean isPaused = false;
    private String confirmedText = "";

    // Запрос разрешений на запись аудио
    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    initSpeechRecognizer();
                } else {
                    showPermissionDeniedMessage();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Привязываем элементы интерфейса
        bindViews();

        // Назначаем обработчики событий
        setListeners();

        // Проверяем и запрашиваем разрешения
        checkAudioPermission();

        // Скрываем клавиатуру при клике вне поля ввода
        findViewById(R.id.root).setOnClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            etResult.clearFocus();
        });

        // Настройка поля результата с возможностью копирования
        tilResult = findViewById(R.id.tilResult);
        tilResult.setEndIconOnClickListener(v -> copyResultAndShowCheck());

        // Скрываем hint когда появляется текст
        etResult.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.length() > 0) {
                    etResult.setHint("");
                } else {
                    etResult.setHint(getString(R.string.state_ready_hint));
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Устанавливаем начальное состояние UI
        updateUiState(State.READY);
    }

    // Привязка всех UI элементов по ID
    private void bindViews() {
        etResult = findViewById(R.id.etResult);
        btnMic = findViewById(R.id.btnMic);
        btnContinue = findViewById(R.id.btnContinue);
        btnStop = findViewById(R.id.btnStop);
        tvStatus = findViewById(R.id.tvStatus);
        flMicContainer = findViewById(R.id.flMicContainer);
    }

    // Назначение обработчиков кликов
    private void setListeners() {
        btnMic.setOnClickListener(v -> {
            if (!isListening) {
                startListening();
            } else {
                stopListening();
            }
        });

        btnContinue.setOnClickListener(v -> {
            if (isPaused) {
                resumeListening();
            }
        });

        btnStop.setOnClickListener(v -> {
            if (isPaused) {
                resetSession();
            }
        });
    }

    // Проверка разрешения на использование микрофона
    private void checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            initSpeechRecognizer();
        } else {
            // Показываем пояснение если нужно
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                    Toast.makeText(this, R.string.permission_rationale, Toast.LENGTH_LONG).show();
                }
            }
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    // Сообщение если доступ к микрофону запрещен
    private void showPermissionDeniedMessage() {
        tvStatus.setText(R.string.permission_denied);
        tvStatus.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
        btnMic.setEnabled(false);
    }

    // Инициализация системы распознавания речи
    private void initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Распознавание речи недоступно", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new MyRecognitionListener());

        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
    }

    // Запуск прослушивания голоса
    private void startListening() {
        if (speechRecognizer == null) {
            Toast.makeText(this, "Recognizer не инициализирован", Toast.LENGTH_SHORT).show();
            return;
        }

        speechRecognizer.startListening(recognizerIntent);
        isListening = true;
        isPaused = false;
        updateUiState(State.LISTENING);
    }

    // Остановка прослушивания
    private void stopListening() {
        if (speechRecognizer != null && isListening) {
            speechRecognizer.stopListening();
        }
        isListening = false;
        isPaused = true;
        updateUiState(State.PAUSED);
    }

    // Продолжение прослушивания
    private void resumeListening() {
        startListening();
    }

    // Сброс всей сессии
    private void resetSession() {
        if (speechRecognizer != null) {
            speechRecognizer.cancel();
        }
        isListening = false;
        isPaused = false;
        confirmedText = "";
        etResult.setText("");
        updateUiState(State.READY);
    }

    // Возможные состояния приложения
    private enum State {
        READY,      // Готов к работе
        LISTENING,  // Идет запись голоса
        PAUSED,     // Пауза/ожидание продолжения
        ERROR       // Ошибка в работе
    }

    // Обновление интерфейса в зависимости от состояния
    private void updateUiState(@NonNull State state) {
        switch (state) {
            case READY:
                tvStatus.setText(R.string.state_ready);
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.white));
                btnMic.setImageResource(R.drawable.ic_mic);
                setMicBackground(R.color.mic_start_bg);
                btnMic.setContentDescription(getString(R.string.btn_start));
                btnMic.setVisibility(View.VISIBLE);
                btnContinue.setVisibility(View.GONE);
                btnStop.setVisibility(View.GONE);
                break;

            case LISTENING:
                tvStatus.setText(R.string.state_listening);
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.white));
                btnMic.setImageResource(R.drawable.ic_mic);
                setMicBackground(R.color.mic_recording_bg);
                btnMic.setContentDescription(getString(R.string.btn_stop));
                btnMic.setVisibility(View.VISIBLE);
                btnContinue.setVisibility(View.GONE);
                btnStop.setVisibility(View.GONE);
                break;

            case PAUSED:
                tvStatus.setText(R.string.state_ready);
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.white));
                btnContinue.setVisibility(View.VISIBLE);
                btnStop.setVisibility(View.VISIBLE);
                setMicBackground(R.color.mic_stop_bg);
                break;

            case ERROR:
                tvStatus.setText(R.string.state_error);
                tvStatus.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
                btnMic.setImageResource(R.drawable.ic_mic);
                setMicBackground(R.color.colorError);
                btnMic.setVisibility(View.VISIBLE);
                btnContinue.setVisibility(View.GONE);
                btnStop.setVisibility(View.GONE);
                break;
        }
    }

    // Изменение цвета фона кнопки микрофона
    private void setMicBackground(int colorResId) {
        GradientDrawable bg = (GradientDrawable) flMicContainer.getBackground();
        bg.setColor(ContextCompat.getColor(this, colorResId));
    }

    // Слушатель событий от системы распознавания речи
    private class MyRecognitionListener implements RecognitionListener {
        @Override
        public void onReadyForSpeech(Bundle params) {
            Log.d(TAG, "onReadyForSpeech");
        }

        @Override
        public void onBeginningOfSpeech() {
            Log.d(TAG, "onBeginningOfSpeech");
        }

        @Override
        public void onRmsChanged(float rmsdB) {
            // Можно использовать для визуализации уровня звука
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
            // Не используется
        }

        @Override
        public void onEndOfSpeech() {
            Log.d(TAG, "onEndOfSpeech");
        }

        @Override
        public void onError(int error) {
            Log.e(TAG, "onError: " + error);
            Toast.makeText(MainActivity.this,
                    "Ошибка: " + getErrorText(error), Toast.LENGTH_SHORT).show();
            updateUiState(State.ERROR);
            isListening = false;
            isPaused = false;
        }

        // Финальный результат распознавания
        @Override
        public void onResults(Bundle results) {
            ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (list != null && !list.isEmpty()) {
                String finalText = list.get(0);
                // Добавляем к уже подтвержденному тексту
                confirmedText = confirmedText.isEmpty() ? finalText
                        : confirmedText + " " + finalText;
                // Обновляем поле ввода
                appendResult(confirmedText + " ");
            }
            isListening = false;
            isPaused = true;
            updateUiState(State.PAUSED);
        }

        // Промежуточные результаты (пока говорим)
        @Override
        public void onPartialResults(Bundle partial) {
            ArrayList<String> list = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (list != null && !list.isEmpty()) {
                String live = confirmedText.isEmpty()
                        ? list.get(0)
                        : confirmedText + " " + list.get(0);
                etResult.setText(live);
                etResult.setSelection(live.length());
            }
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
            // Не используется
        }
    }

    // Преобразование кодов ошибок в читаемый текст
    private String getErrorText(int errorCode) {
        switch (errorCode) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Проблема с аудио";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Недостаточно прав";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Нет совпадений";
            default:
                return "Неизвестная ошибка";
        }
    }

    // Копирование текста с временной заменой иконки
    private void copyResultAndShowCheck() {
        String text = etResult.getText().toString();
        if (text.isEmpty()) {
            Toast.makeText(this, "Нечего копировать", Toast.LENGTH_SHORT).show();
            return;
        }

        // Копируем в буфер обмена
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("SpeechResult", text);
        clipboard.setPrimaryClip(clip);
        Toast.makeText(this, "Текст скопирован", Toast.LENGTH_SHORT).show();

        // Меняем иконку на галочку
        tilResult.setEndIconDrawable(ContextCompat.getDrawable(this, R.drawable.ic_check));

        // Через 1.5 секунды возвращаем исходную иконку
        iconHandler.removeCallbacksAndMessages(null);
        iconHandler.postDelayed(() -> {
            tilResult.setEndIconDrawable(ContextCompat.getDrawable(this, R.drawable.ic_copy));
        }, 1500);
    }

    // Добавление текста в поле результата
    private void appendResult(String text) {
        etResult.setText(text);
        etResult.setSelection(text.length());
    }

    // Освобождение ресурсов при закрытии
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
        }
    }

    // Обновление UI при возвращении на экран
    @Override
    protected void onResume() {
        super.onResume();
        if (!isListening && !isPaused) {
            updateUiState(State.READY);
        }
    }
}
