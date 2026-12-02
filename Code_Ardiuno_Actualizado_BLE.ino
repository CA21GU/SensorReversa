
#include <ArduinoBLE.h>

// =====================================
// CONFIGURACION DE PINES
// =====================================

const int pinTrigger = 7;
const int pinEcho = 8;
const int pinLED = 6;

// =====================================
// IDENTIFICADORES BLUETOOTH BLE
// Deben coincidir con Android Studio
// =====================================

BLEService sensorService(
  "12345678-1234-1234-1234-1234567890ab"
);

// Caracteristica que envia las mediciones
BLEStringCharacteristic sensorCharacteristic(
  "abcd1234-5678-1234-5678-1234567890ab",
  BLERead | BLENotify,
  32
);

// Caracteristica que recibira comandos Android
BLEStringCharacteristic commandCharacteristic(
  "bcde1234-5678-1234-5678-1234567890ab",
  BLEWrite,
  20
);

// =====================================
// VARIABLES
// =====================================

bool modoAutomatico = true;
bool ledManualState = false;

int distancia = -1;

// =====================================
// MEDIR DISTANCIA HC-SR04
// =====================================

int medirDistancia() {

  digitalWrite(pinTrigger, LOW);
  delayMicroseconds(2);

  digitalWrite(pinTrigger, HIGH);
  delayMicroseconds(10);

  digitalWrite(pinTrigger, LOW);

  unsigned long duracion = pulseIn(
    pinEcho,
    HIGH,
    30000UL
  );

  // No se recibio respuesta del sensor
  if (duracion == 0) {
    return -1;
  }

  int distanciaCm =
    (duracion * 0.0343f) / 2.0f;

  // Validar rango aproximado del sensor
  if (distanciaCm < 1 || distanciaCm > 400) {
    return -1;
  }

  return distanciaCm;
}

// =====================================
// CONTROL DEL LED
// =====================================

void actualizarLED() {

  bool estadoLED;

  if (modoAutomatico) {

    // LED encendido entre 1 y 5 cm
    estadoLED = (
      distancia > 0 &&
      distancia < 6
    );

  } else {

    // Modo manual
    estadoLED = ledManualState;
  }

  digitalWrite(
    pinLED,
    estadoLED ? HIGH : LOW
  );
}

// =====================================
// RECIBIR COMANDOS DE ANDROID
// =====================================

void recibirComandos() {

  if (commandCharacteristic.written()) {

    String comando = commandCharacteristic.value();

    comando.trim();
    comando.toUpperCase();

    if (comando == "AUTO") {

      modoAutomatico = true;

      Serial.println("Modo automatico activado");

    }

    else if (comando == "MANUAL") {

      modoAutomatico = false;

      Serial.println("Modo manual activado");

    }

    else if (comando == "LED_ON") {

      if (!modoAutomatico) {

        ledManualState = true;

        Serial.println("LED encendido manualmente");
      }
    }

    else if (comando == "LED_OFF") {

      if (!modoAutomatico) {

        ledManualState = false;

        Serial.println("LED apagado manualmente");
      }
    }

    else {

      Serial.print("Comando desconocido: ");
      Serial.println(comando);
    }
  }
}

// =====================================
// CONFIGURACION INICIAL
// =====================================

void setup() {

  Serial.begin(9600);

  pinMode(pinTrigger, OUTPUT);
  pinMode(pinEcho, INPUT);
  pinMode(pinLED, OUTPUT);

  digitalWrite(pinLED, LOW);

  // Iniciar Bluetooth
  if (!BLE.begin()) {

    Serial.println("ERROR: No se pudo iniciar BLE");

    while (true) {
      delay(1000);
    }
  }

  // Nombre visible en Android
  BLE.setLocalName("SensorReversa");

  // Asociar caracteristicas al servicio
  sensorService.addCharacteristic(
    sensorCharacteristic
  );

  sensorService.addCharacteristic(
    commandCharacteristic
  );

  // Registrar servicio
  BLE.setAdvertisedService(sensorService);

  BLE.addService(sensorService);

  // Valor inicial
  sensorCharacteristic.writeValue(
    "-1,auto,0"
  );

  // Comenzar publicidad Bluetooth
  BLE.advertise();

  Serial.println("--------------------------------");
  Serial.println("SENSOR DE REVERSA INICIADO");
  Serial.println("Bluetooth: SensorReversa");
  Serial.println("BLE listo para conexiones");
  Serial.println("--------------------------------");
}

// =====================================
// BUCLE PRINCIPAL
// =====================================

void loop() {

  // Mantener BLE activo
  BLE.poll();

  // Leer comandos de Android
  recibirComandos();

  // Medir distancia
  distancia = medirDistancia();

  // Actualizar LED
  actualizarLED();

  // Preparar datos
  String modoTexto = modoAutomatico
    ? "auto"
    : "manual";

  bool estadoLED = (
    digitalRead(pinLED) == HIGH
  );

  // Formato: distancia,modo,led
  String mensaje =
    String(distancia) + "," +
    modoTexto + "," +
    String(estadoLED ? "1" : "0");

  // Enviar medicion mediante BLE
  sensorCharacteristic.writeValue(mensaje);

  // Mostrar informacion por puerto serial
  Serial.print("Distancia: ");
  Serial.print(distancia);

  Serial.print(" cm | Modo: ");
  Serial.print(modoTexto);

  Serial.print(" | LED: ");
  Serial.println(
    estadoLED ? "ENCENDIDO" : "APAGADO"
  );

  delay(250);
}
