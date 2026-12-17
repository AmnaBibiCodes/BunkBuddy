"""Train BunkBuddy's attendance-risk MLP using simulated student data.

The model estimates the probability that final semester attendance will fall
below the student's required threshold. Synthetic results are for a prototype,
not evidence of real-world predictive accuracy.
"""
from __future__ import annotations

import json
from pathlib import Path

import numpy as np
import tensorflow as tf
from sklearn.metrics import (
    accuracy_score,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)
from sklearn.model_selection import train_test_split

ROOT = Path(__file__).resolve().parent
MODEL_PATH = ROOT / "bunkbuddy_attendance_risk.keras"
TFLITE_PATH = ROOT / "bunkbuddy_attendance_risk.tflite"
METRICS_PATH = ROOT / "training_metrics.json"
FEATURES_PATH = ROOT / "feature_config.json"

FEATURE_NAMES = [
    "classes_attended",
    "classes_missed",
    "classes_remaining",
    "required_attendance_pct",
    "recent_absence_rate",
]


def generate_synthetic_data(
    samples: int = 30_000,
    simulations_per_student: int = 40,
    seed: int = 42,
) -> tuple[np.ndarray, np.ndarray]:
    """Create varied attendance histories and Monte-Carlo future outcomes."""
    rng = np.random.default_rng(seed)

    completed = rng.integers(5, 101, size=samples)
    remaining = rng.integers(5, 61, size=samples)
    required_pct = rng.uniform(65.0, 90.0, size=samples)

    # Each synthetic student has an underlying attendance habit.
    habit_absence_rate = rng.beta(2.2, 7.0, size=samples)
    missed = rng.binomial(completed, habit_absence_rate)
    attended = completed - missed

    # Recent behaviour is informative but deliberately noisy.
    recent_absence_rate = np.clip(
        0.65 * habit_absence_rate + rng.normal(0.0, 0.10, size=samples),
        0.0,
        1.0,
    )

    # Simulate several plausible futures for each student. Future behaviour
    # can improve or worsen slightly compared with the recent absence rate.
    future_rates = np.clip(
        recent_absence_rate[:, None]
        + rng.normal(0.0, 0.08, size=(samples, simulations_per_student)),
        0.0,
        1.0,
    )
    future_missed = rng.binomial(remaining[:, None], future_rates)
    final_attendance_pct = (
        (attended[:, None] + remaining[:, None] - future_missed)
        / (completed[:, None] + remaining[:, None])
    ) * 100.0

    # A student is labelled "at risk" when at least half of simulated futures
    # finish below the required attendance threshold.
    risk = (
        (final_attendance_pct < required_pct[:, None]).mean(axis=1) >= 0.5
    ).astype(np.float32)

    features = np.column_stack(
        [
            attended,
            missed,
            remaining,
            required_pct,
            recent_absence_rate,
        ]
    ).astype(np.float32)

    return features, risk


def main() -> None:
    tf.keras.utils.set_random_seed(42)

    x, y = generate_synthetic_data()
    x_train, x_test, y_train, y_test = train_test_split(
        x,
        y,
        test_size=0.20,
        random_state=42,
        stratify=y,
    )

    normalizer = tf.keras.layers.Normalization(axis=-1)
    normalizer.adapt(x_train)

    model = tf.keras.Sequential(
        [
            tf.keras.layers.Input(shape=(len(FEATURE_NAMES),), dtype=tf.float32),
            normalizer,
            tf.keras.layers.Dense(32, activation="relu"),
            tf.keras.layers.Dropout(0.15),
            tf.keras.layers.Dense(16, activation="relu"),
            tf.keras.layers.Dense(1, activation="sigmoid"),
        ],
        name="bunkbuddy_attendance_risk_mlp",
    )

    model.compile(
        optimizer=tf.keras.optimizers.Adam(learning_rate=0.001),
        loss="binary_crossentropy",
        metrics=[
            tf.keras.metrics.BinaryAccuracy(name="accuracy"),
            tf.keras.metrics.Precision(name="precision"),
            tf.keras.metrics.Recall(name="recall"),
            tf.keras.metrics.AUC(name="auc"),
        ],
    )

    callbacks = [
        tf.keras.callbacks.EarlyStopping(
            monitor="val_loss",
            patience=5,
            restore_best_weights=True,
        )
    ]

    model.fit(
        x_train,
        y_train,
        validation_split=0.20,
        epochs=40,
        batch_size=128,
        callbacks=callbacks,
        verbose=2,
    )

    probabilities = model.predict(x_test, verbose=0).ravel()
    predictions = (probabilities >= 0.5).astype(np.int32)

    metrics = {
        "test_samples": int(len(y_test)),
        "positive_risk_rate": float(y.mean()),
        "accuracy": float(accuracy_score(y_test, predictions)),
        "precision": float(precision_score(y_test, predictions, zero_division=0)),
        "recall": float(recall_score(y_test, predictions, zero_division=0)),
        "f1_score": float(f1_score(y_test, predictions, zero_division=0)),
        "roc_auc": float(roc_auc_score(y_test, probabilities)),
        "confusion_matrix": confusion_matrix(y_test, predictions).tolist(),
        "warning": (
            "Evaluation uses synthetic data only. These metrics do not establish "
            "real-world accuracy."
        ),
    }

    model.save(MODEL_PATH)
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    TFLITE_PATH.write_bytes(converter.convert())

    METRICS_PATH.write_text(json.dumps(metrics, indent=2), encoding="utf-8")
    FEATURES_PATH.write_text(
        json.dumps(
            {
                "model_name": "BunkBuddy Attendance Risk MLP",
                "input_order": FEATURE_NAMES,
                "input_dtype": "float32",
                "input_shape": [1, len(FEATURE_NAMES)],
                "output": "risk probability from 0.0 to 1.0",
                "default_risk_cutoff": 0.5,
                "risk_label": "1 = at risk of finishing below required attendance",
            },
            indent=2,
        ),
        encoding="utf-8",
    )

    print(json.dumps(metrics, indent=2))
    print(f"Saved Keras model: {MODEL_PATH}")
    print(f"Saved TensorFlow Lite model: {TFLITE_PATH}")


if __name__ == "__main__":
    main()
