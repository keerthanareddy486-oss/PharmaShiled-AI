import json

from app.model_training import train_model


def main() -> None:
    evaluation = train_model()
    print("Synthetic demonstration evaluation (not clinical evidence):")
    print(json.dumps(evaluation, indent=2))


if __name__ == "__main__":
    main()
