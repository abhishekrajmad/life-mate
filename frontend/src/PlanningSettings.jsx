import { useEffect, useState } from 'react';
import { Plus, RefreshCw, Save, X } from 'lucide-react';
import { apiFetch } from './api';

function toFormSettings(settings) {
  return {
    monthlyIncome: settings.monthlyIncome == null ? '' : String(settings.monthlyIncome),
    categories: (settings.categories ?? []).map((category) => ({
      ...category,
      key: category.id ?? `custom-${category.name.toLowerCase()}`,
      monthlyBudgetLimit: String(category.monthlyBudgetLimit ?? 0),
    })),
  };
}

async function readError(response, fallback) {
  const body = await response.json().catch(() => ({}));
  return body.message || body.detail || fallback;
}

export default function PlanningSettings({
  initialSettings,
  isInitialSetup = false,
  onComplete,
  onClose,
  onSaved,
}) {
  const [form, setForm] = useState(() => initialSettings ? toFormSettings(initialSettings) : null);
  const [newCategoryName, setNewCategoryName] = useState('');
  const [newCategoryBudget, setNewCategoryBudget] = useState('0');
  const [loading, setLoading] = useState(!initialSettings);
  const [loadAttempt, setLoadAttempt] = useState(0);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    if (initialSettings) return undefined;
    let active = true;

    apiFetch('/onboarding/settings')
      .then(async (response) => {
        if (!response.ok) throw new Error(await readError(response, 'Could not load planning settings.'));
        const settings = await response.json();
        if (active) setForm(toFormSettings(settings));
      })
      .catch((loadError) => {
        if (active) setError(loadError.message || 'Could not load planning settings.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [initialSettings, loadAttempt]);

  const updateCategory = (categoryKey, changes) => {
    setForm((current) => ({
      ...current,
      categories: current.categories.map((category) => (
        category.key === categoryKey ? { ...category, ...changes } : category
      )),
    }));
  };

  const addCategory = (event) => {
    event.preventDefault();
    const name = newCategoryName.trim();
    if (!name || name.length > 50) {
      setError('Category names must contain between 1 and 50 characters.');
      return;
    }
    if (form.categories.some((category) => category.name.toLowerCase() === name.toLowerCase())) {
      setError('A category with that name already exists.');
      return;
    }

    setError('');
    setForm((current) => ({
      ...current,
      categories: [
        ...current.categories,
        {
          id: null,
          key: `custom-${name.toLowerCase()}`,
          name,
          active: true,
          suggested: false,
          monthlyBudgetLimit: newCategoryBudget || '0',
        },
      ],
    }));
    setNewCategoryName('');
    setNewCategoryBudget('0');
  };

  const saveSettings = async (event) => {
    event.preventDefault();
    if (saving || !form) return;
    setSaving(true);
    setError('');
    setNotice('');

    try {
      const response = await apiFetch('/onboarding/settings', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          monthlyIncome: form.monthlyIncome.trim() === '' ? null : form.monthlyIncome,
          categories: form.categories.map(({ id, name, active, monthlyBudgetLimit }) => ({
            id,
            name,
            active,
            monthlyBudgetLimit,
          })),
        }),
      });
      if (!response.ok) throw new Error(await readError(response, 'Could not save planning settings.'));
      const settings = await response.json();
      const updatedForm = toFormSettings(settings);
      setForm(updatedForm);
      if (isInitialSetup) {
        onComplete?.(settings);
      } else {
        setNotice('Planning settings saved.');
        onSaved?.(settings);
      }
    } catch (saveError) {
      setError(saveError.message || 'Could not save planning settings.');
    } finally {
      setSaving(false);
    }
  };

  const skipSetup = async () => {
    if (saving) return;
    setSaving(true);
    setError('');
    try {
      const response = await apiFetch('/onboarding/settings/skip', { method: 'POST' });
      if (!response.ok) throw new Error(await readError(response, 'Could not skip planning setup.'));
      onComplete?.({ ...initialSettings, setupCompleted: true });
    } catch (skipError) {
      setError(skipError.message || 'Could not skip planning setup.');
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <section aria-busy="true" className="rounded-2xl border border-slate-800 bg-slate-900 p-6 text-sm text-slate-300">
        Loading your planning settings...
      </section>
    );
  }

  if (!form) {
    return (
      <section className="rounded-2xl border border-rose-500/30 bg-rose-500/10 p-6 text-rose-200">
        <p role="alert">{error || 'Planning settings are unavailable.'}</p>
        <button
          type="button"
          onClick={() => {
            setError('');
            setLoading(true);
            setLoadAttempt((attempt) => attempt + 1);
          }}
          className="mt-3 rounded-lg bg-rose-500/15 px-3 py-2 text-sm"
        >
          Retry
        </button>
      </section>
    );
  }

  return (
    <section className="rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-xl">
      <div className="mb-5 flex items-start justify-between gap-4">
        <div>
          <h2 className="text-lg font-semibold text-slate-100">
            {isInitialSetup ? 'Set up your monthly plan' : 'Income and category settings'}
          </h2>
          <p className="mt-1 text-sm text-slate-400">
            This is your overall monthly spending plan; category budgets below organize it. It never changes your account balance. Turn categories off to hide them from new entries; their history is kept.
          </p>
        </div>
        {!isInitialSetup && onClose && (
          <button type="button" onClick={onClose} aria-label="Close settings" className="rounded-lg p-2 text-slate-400 hover:bg-slate-800 hover:text-white">
            <X className="h-4 w-4" />
          </button>
        )}
      </div>

      <form onSubmit={saveSettings} className="space-y-6">
        <label className="block max-w-sm text-sm text-slate-300">
          Monthly budget (optional)
          <input
            type="number"
            min="0"
            max="9999999999.99"
            step="0.01"
            value={form.monthlyIncome}
            onChange={(event) => setForm((current) => ({ ...current, monthlyIncome: event.target.value }))}
            placeholder="e.g. 75000"
            className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100"
          />
        </label>

        <div>
          <div className="mb-3 flex items-center justify-between gap-3">
            <div>
              <h3 className="font-medium text-slate-100">Categories and monthly budgets</h3>
              <p className="text-xs text-slate-400">Suggested categories start with their current default budgets.</p>
            </div>
          </div>
          <div className="space-y-2">
            {form.categories.map((category) => (
              <div key={category.key} className="grid grid-cols-[1fr_auto] items-center gap-3 rounded-xl border border-slate-800 bg-slate-950/60 p-3 sm:grid-cols-[minmax(0,1fr)_auto_10rem]">
                <label className="flex min-w-0 items-center gap-3 text-sm text-slate-200">
                  <input
                    type="checkbox"
                    checked={category.active}
                    onChange={(event) => updateCategory(category.key, { active: event.target.checked })}
                    className="h-4 w-4 accent-emerald-500"
                  />
                  <span className="truncate">{category.name}</span>
                  <span className="hidden text-[10px] uppercase tracking-wide text-slate-500 sm:inline">
                    {category.suggested ? 'Suggested' : 'Custom'}
                  </span>
                </label>
                <span className="text-xs text-slate-500 sm:hidden">Budget</span>
                <label className="text-xs text-slate-400">
                  <span className="sr-only">{category.name} monthly budget</span>
                  <input
                    type="number"
                    min="0"
                    max="9999999999.99"
                    step="0.01"
                    value={category.monthlyBudgetLimit}
                    onChange={(event) => updateCategory(category.key, { monthlyBudgetLimit: event.target.value })}
                    className="w-full rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
                  />
                </label>
              </div>
            ))}
          </div>
        </div>

        <div className="rounded-xl border border-slate-800 bg-slate-950/60 p-4">
          <h3 className="mb-3 text-sm font-medium text-slate-200">Add a custom category</h3>
          <div className="grid gap-3 sm:grid-cols-[1fr_10rem_auto]">
            <label className="text-xs text-slate-400">
              Category name
              <input
                type="text"
                maxLength="50"
                value={newCategoryName}
                onChange={(event) => setNewCategoryName(event.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
              />
            </label>
            <label className="text-xs text-slate-400">
              Monthly budget
              <input
                type="number"
                min="0"
                max="9999999999.99"
                step="0.01"
                value={newCategoryBudget}
                onChange={(event) => setNewCategoryBudget(event.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm text-slate-100"
              />
            </label>
            <button type="button" onClick={addCategory} className="mt-4 flex items-center justify-center gap-2 rounded-lg border border-slate-700 px-3 py-2 text-sm text-slate-200 hover:bg-slate-800">
              <Plus className="h-4 w-4" />
              Add
            </button>
          </div>
        </div>

        {error && <p role="alert" className="text-sm text-rose-300">{error}</p>}
        {notice && <p role="status" className="text-sm text-emerald-300">{notice}</p>}

        <div className="flex flex-wrap gap-3">
          <button type="submit" disabled={saving} className="flex items-center gap-2 rounded-lg bg-emerald-500 px-4 py-2 text-sm font-semibold text-slate-950 disabled:opacity-50">
            {saving ? <RefreshCw className="h-4 w-4 animate-spin" /> : <Save className="h-4 w-4" />}
            {isInitialSetup ? 'Save and continue' : 'Save changes'}
          </button>
          {isInitialSetup && (
            <button type="button" onClick={skipSetup} disabled={saving} className="rounded-lg border border-slate-700 px-4 py-2 text-sm text-slate-300 disabled:opacity-50">
              Skip for now
            </button>
          )}
        </div>
      </form>
    </section>
  );
}
