# Cost model (owner: Fatima, Mon 21 Dec 4–6 PM)

Offline only: the app never runs Python. The notebook trains three scikit-learn quantile models (0.1 / 0.5 / 0.9) on `data/service_prices.csv` and exports:
- `data/cost_quantiles.csv`: procedureCode, hospitalCategory, cityTier, roomCategory, low, mid, high (integer rupees, low ≤ mid ≤ high)
- `data/metrics.json`: { modelVersion, trainingRows, maeMedian, intervalCoverage }
- charts in `ml/charts/` for the AI/ML slide

The full step-by-step prompt is in `docs/design-pack.md` under "Data (Zuha) and cost model (Fatima)".

```bash
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
jupyter notebook cost_model.ipynb
```
Push to `feat/fatima-ml`, or send the two files to Ilma. They can be dropped in until 7 PM Monday.
