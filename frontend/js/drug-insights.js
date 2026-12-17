"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const sidebar = document.getElementById("insights-sidebar");
  const menuToggle = document.getElementById("insights-menu-toggle");
  const sidebarScrim = document.getElementById("insights-scrim");
  const medicineFilter = document.getElementById("medicine-filter");
  const monthFilter = document.getElementById("month-filter");
  const priorityFilter = document.getElementById("priority-filter");
  const reportNavCount = document.getElementById("insights-report-nav-count");
  const toastRegion = document.getElementById("insights-toast");
  const chartInstances = {};
  const priorityOrder = ["LOW", "MEDIUM", "HIGH"];
  let storedReports = [];

  function closeSidebar() {
    sidebar.classList.remove("is-open");
    sidebarScrim.classList.remove("is-visible");
    menuToggle.setAttribute("aria-expanded", "false");
  }

  menuToggle.addEventListener("click", () => {
    const isOpen = sidebar.classList.toggle("is-open");
    sidebarScrim.classList.toggle("is-visible", isOpen);
    menuToggle.setAttribute("aria-expanded", String(isOpen));
  });
  sidebarScrim.addEventListener("click", closeSidebar);
  sidebar.querySelectorAll(".nav-link").forEach((link) => link.addEventListener("click", closeSidebar));

  function showToast(message) {
    const toast = document.createElement("div");
    toast.className = "insights-toast";
    toast.textContent = message;
    toastRegion.append(toast);
    window.setTimeout(() => toast.remove(), 3200);
  }

  document.getElementById("logout-button").addEventListener("click", async () => {
    try {
      await window.PharmaShieldApi.logout();
      window.location.assign("/login.html");
    } catch (error) {
      showToast(`Logout failed: ${error.message}`);
    }
  });
  document.getElementById("insights-notifications").addEventListener("click", () => {
    showToast("These are synthetic sample insights. Live notifications are not connected.");
  });
  document.getElementById("insights-profile").addEventListener("click", async () => {
    try {
      const user = await window.PharmaShieldApi.getCurrentUser();
      showToast(`Signed in as ${user.fullName} (${user.role.replaceAll("_", " ")}).`);
    } catch (error) {
      showToast(error.message);
    }
  });

  // Chart instances are created once and then updated whenever a filter changes.
  function initializeCharts() {
    if (!window.Chart) {
      document.querySelectorAll(".insight-chart-wrap canvas").forEach((canvas) => {
        canvas.hidden = true;
        const fallback = canvas.parentElement.querySelector(".chart-fallback");
        if (fallback) fallback.hidden = false;
      });
      return;
    }

    Chart.defaults.font.family = '"DM Sans", sans-serif';
    Chart.defaults.color = "#8795a7";
    Chart.defaults.animation.duration = 350;

    chartInstances.trend = new Chart(document.getElementById("monthly-trend-chart"), {
      type: "line",
      data: {
        labels: [],
        datasets: [{
          label: "Stored reports",
          data: [],
          borderColor: "#5b91e5",
          backgroundColor: "rgba(91,145,229,.12)",
          fill: true,
          tension: 0.35,
          borderWidth: 2,
          pointRadius: 2.5,
          pointHoverRadius: 4,
          pointBackgroundColor: "#fff",
          pointBorderWidth: 2,
        }],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { display: true, position: "bottom", labels: { usePointStyle: true, boxWidth: 8, boxHeight: 8, padding: 15, font: { size: 9 } } },
          tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 6, titleFont: { size: 9 }, bodyFont: { size: 9 } },
        },
        scales: {
          x: { grid: { display: false }, border: { display: false }, ticks: { font: { size: 8 }, maxRotation: 0 } },
          y: { beginAtZero: true, ticks: { precision: 0, stepSize: 2, font: { size: 8 } }, grid: { color: "#f0f3f6" }, border: { display: false } },
        },
      },
    });

    chartInstances.drugs = new Chart(document.getElementById("drug-distribution-chart"), {
      type: "bar",
      data: {
        labels: [],
        datasets: [{ label: "Stored reports", data: [], backgroundColor: "#72a2e8", hoverBackgroundColor: "#4e89d7", borderRadius: 4, borderSkipped: false, maxBarThickness: 30 }],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        indexAxis: "y",
        plugins: {
          legend: { display: true, position: "bottom", labels: { usePointStyle: true, boxWidth: 8, boxHeight: 8, padding: 15, font: { size: 9 } } },
          tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 6, titleFont: { size: 9 }, bodyFont: { size: 9 } },
        },
        scales: {
          x: { beginAtZero: true, ticks: { precision: 0, stepSize: 1, font: { size: 8 } }, grid: { color: "#f0f3f6" }, border: { display: false } },
          y: { grid: { display: false }, border: { display: false }, ticks: { font: { size: 9 } } },
        },
      },
    });

    const doughnutOptions = {
      responsive: true,
      maintainAspectRatio: false,
      cutout: "59%",
      plugins: {
        legend: { display: true, position: "bottom", labels: { usePointStyle: true, boxWidth: 8, boxHeight: 8, padding: 12, font: { size: 8 } } },
        tooltip: { backgroundColor: "#17304f", padding: 9, cornerRadius: 6, titleFont: { size: 9 }, bodyFont: { size: 9 } },
      },
    };

    chartInstances.categories = new Chart(document.getElementById("reaction-category-chart"), {
      type: "doughnut",
      data: { labels: [], datasets: [{ label: "Reported symptoms", data: [], backgroundColor: ["#5b91e5", "#59b596", "#efbd65", "#b7a6df"], borderColor: "#fff", borderWidth: 3, hoverOffset: 4 }] },
      options: doughnutOptions,
    });

    chartInstances.priorities = new Chart(document.getElementById("priority-distribution-chart"), {
      type: "doughnut",
      data: { labels: priorityOrder, datasets: [{ label: "Stored reports", data: [], backgroundColor: ["#63b99b", "#efc16b", "#e79686"], borderColor: "#fff", borderWidth: 3, hoverOffset: 4 }] },
      options: doughnutOptions,
    });
  }

  function countBy(records, key) {
    return records.reduce((counts, record) => {
      counts[record[key]] = (counts[record[key]] || 0) + 1;
      return counts;
    }, {});
  }

  function countSymptoms(records) {
    return records.reduce((counts, record) => {
      record.symptoms.forEach((symptom) => {
        counts[symptom] = (counts[symptom] || 0) + 1;
      });
      return counts;
    }, {});
  }

  function rankedCounts(counts) {
    return Object.entries(counts).sort((left, right) => right[1] - left[1] || left[0].localeCompare(right[0]));
  }

  function updateMetricCards(records) {
    const medicines = rankedCounts(countBy(records, "medicine"));
    const reactions = rankedCounts(countSymptoms(records));
    const highPriorityCount = records.filter((record) => record.priority === "HIGH").length;
    document.getElementById("stat-total").textContent = String(records.length);
    document.getElementById("stat-top-drug").textContent = medicines.length ? medicines[0][0] : "No data";
    document.getElementById("stat-top-drug-foot").textContent = medicines.length ? `${medicines[0][1]} stored reports` : "No matching reports";
    document.getElementById("stat-top-reaction").textContent = reactions.length ? reactions[0][0] : "No data";
    document.getElementById("stat-top-reaction-foot").textContent = reactions.length ? `${reactions[0][1]} stored reports` : "No matching reports";
    document.getElementById("stat-high-priority").textContent = String(highPriorityCount);
  }

  function renderRankingList(container, emptyState, entries, total, emptyMessage) {
    container.replaceChildren();
    emptyState.hidden = entries.length > 0;
    emptyState.textContent = emptyMessage;
    const maximum = entries.length ? entries[0][1] : 0;

    entries.forEach(([label, count]) => {
      const item = document.createElement("li");
      const name = document.createElement("span");
      name.className = "ranking-label";
      name.textContent = label;
      const track = document.createElement("span");
      track.className = "ranking-track";
      track.setAttribute("aria-hidden", "true");
      const fill = document.createElement("span");
      fill.style.width = `${maximum ? Math.max(8, (count / maximum) * 100) : 0}%`;
      track.append(fill);
      const value = document.createElement("strong");
      value.className = "ranking-count";
      value.textContent = String(count);
      value.setAttribute("aria-label", `${count} of ${total} reports`);
      item.append(name, track, value);
      container.append(item);
    });
  }

  function updateRankingLists(records) {
    const medicineCounts = rankedCounts(countBy(records, "medicine")).slice(0, 5);
    const symptomCounts = rankedCounts(countSymptoms(records)).slice(0, 5);
    renderRankingList(
      document.getElementById("top-medicines-list"),
      document.getElementById("medicines-empty"),
      medicineCounts,
      records.length,
      "No medicine reports match these filters.",
    );
    renderRankingList(
      document.getElementById("top-symptoms-list"),
      document.getElementById("symptoms-empty"),
      symptomCounts,
      records.length,
      "No reaction reports match these filters.",
    );
  }

  function renderRecentReports(records) {
    const tableBody = document.getElementById("recent-reports-body");
    const sortedRecords = [...records].sort((left, right) => right.date.localeCompare(left.date) || right.id.localeCompare(left.id));
    const recentRecords = sortedRecords.slice(0, 8);
    tableBody.replaceChildren();
    document.getElementById("reports-empty").hidden = recentRecords.length > 0;
    document.getElementById("recent-count").textContent = `${recentRecords.length} shown`;
    document.getElementById("table-count").textContent = `Showing ${recentRecords.length} of ${records.length} stored reports`;

    recentRecords.forEach((record) => {
      const row = document.createElement("tr");
      const idCell = row.insertCell();
      const id = document.createElement("span");
      id.className = "insight-report-id";
      id.textContent = record.id;
      idCell.append(id);

      const medicineCell = row.insertCell();
      const medicine = document.createElement("span");
      medicine.className = "insight-medicine";
      medicine.textContent = record.medicine;
      medicineCell.append(medicine);

      row.insertCell().textContent = record.reaction;
      const priorityCell = row.insertCell();
      const priority = document.createElement("span");
      priority.className = `insight-priority priority-${record.priority.toLowerCase()}`;
      priority.textContent = record.priority;
      priorityCell.append(priority);
      row.insertCell().textContent = new Intl.DateTimeFormat("en", { month: "short", day: "numeric", year: "numeric" }).format(new Date(`${record.date}T12:00:00`));

      const statusCell = row.insertCell();
      const status = document.createElement("span");
      status.className = "insight-status";
      status.textContent = record.status;
      statusCell.append(status);

      const actionCell = row.insertCell();
      const actionButton = document.createElement("button");
      actionButton.className = "insight-action";
      actionButton.type = "button";
      actionButton.textContent = "Details";
      actionButton.setAttribute("aria-label", `View report ${record.id}`);
      actionButton.addEventListener("click", () => showToast(`${record.id}: ${record.priority} priority, ${record.status} review. Human review is required.`));
      actionCell.append(actionButton);
      tableBody.append(row);
    });
  }

  function updateChartEmptyState(chartId, emptyStateId, hasRecords) {
    const chart = chartInstances[chartId];
    if (!chart) return;
    const canvas = chart.canvas;
    const emptyState = document.getElementById(emptyStateId);
    canvas.hidden = !hasRecords;
    emptyState.hidden = hasRecords;
    if (hasRecords) chart.resize();
  }

  function updateCharts(records) {
    if (!window.Chart) return;

    const monthKeys = Array.from({ length: 12 }, (_, index) => {
      const month = new Date();
      month.setDate(1);
      month.setMonth(month.getMonth() - 11 + index);
      return `${month.getFullYear()}-${String(month.getMonth() + 1).padStart(2, "0")}`;
    });
    const monthlyCounts = monthKeys.map((key) => records.filter((record) => record.date.startsWith(key)).length);

    const drugEntries = rankedCounts(countBy(records, "medicine")).slice(0, 6);
    const symptomEntries = rankedCounts(countSymptoms(records)).slice(0, 4);
    const priorityCounts = countBy(records, "priority");
    const hasRecords = records.length > 0;

    chartInstances.trend.data.datasets[0].data = monthlyCounts;
    chartInstances.trend.data.labels = monthKeys.map((key) => {
      const [year, month] = key.split("-");
      return new Intl.DateTimeFormat("en", { month: "short" }).format(new Date(Number(year), Number(month) - 1, 1));
    });
    chartInstances.trend.update();
    chartInstances.drugs.data.labels = drugEntries.map(([medicine]) => medicine);
    chartInstances.drugs.data.datasets[0].data = drugEntries.map(([, count]) => count);
    chartInstances.drugs.update();
    chartInstances.categories.data.labels = symptomEntries.map(([symptom]) => symptom);
    chartInstances.categories.data.datasets[0].data = symptomEntries.map(([, count]) => count);
    chartInstances.categories.update();
    chartInstances.priorities.data.datasets[0].data = priorityOrder.map((priority) => priorityCounts[priority] || 0);
    chartInstances.priorities.update();

    updateChartEmptyState("trend", "monthly-empty", hasRecords);
    updateChartEmptyState("drugs", "drug-empty", hasRecords);
    updateChartEmptyState("categories", "category-empty", hasRecords);
    updateChartEmptyState("priorities", "priority-empty", hasRecords);
  }

  function applyFilters() {
    const selectedMedicine = medicineFilter.value;
    const selectedMonth = monthFilter.value;
    const selectedPriority = priorityFilter.value;
    const filteredRecords = storedReports.filter((record) => {
      const matchesMedicine = !selectedMedicine || record.medicine === selectedMedicine;
      const matchesMonth = !selectedMonth || record.date.slice(0, 7) === selectedMonth;
      const matchesPriority = !selectedPriority || record.priority === selectedPriority;
      return matchesMedicine && matchesMonth && matchesPriority;
    });

    updateMetricCards(filteredRecords);
    updateRankingLists(filteredRecords);
    renderRecentReports(filteredRecords);
    updateCharts(filteredRecords);
    document.getElementById("filtered-report-count").textContent = `${filteredRecords.length} matching stored reports`;
  }

  function populateFilters() {
    const medicines = [...new Set(storedReports.map((report) => report.medicine))].sort((a, b) => a.localeCompare(b));
    const months = [...new Set(storedReports.map((report) => report.date.slice(0, 7)))].sort().reverse();
    medicineFilter.replaceChildren(new Option("All medicines", ""));
    medicines.forEach((medicine) => medicineFilter.add(new Option(medicine, medicine)));
    monthFilter.replaceChildren(new Option("All months", ""));
    months.forEach((monthKey) => {
      const [year, month] = monthKey.split("-");
      const label = new Intl.DateTimeFormat("en", { month: "long", year: "numeric" })
        .format(new Date(Number(year), Number(month) - 1, 1));
      monthFilter.add(new Option(label, monthKey));
    });
  }

  async function loadReports() {
    const reportsEmpty = document.getElementById("reports-empty");
    const filteredCount = document.getElementById("filtered-report-count");
    reportsEmpty.textContent = "Loading stored reports…";
    reportsEmpty.hidden = false;
    filteredCount.textContent = "Loading…";
    try {
      const reports = await window.PharmaShieldApi.getReports();
      storedReports = reports.map((report) => ({
        id: String(report.id),
        medicine: report.medicineName,
        reaction: report.reportedSymptoms,
        symptoms: report.extractedSymptoms && report.extractedSymptoms.length
          ? report.extractedSymptoms
          : [report.reportedSymptoms],
        priority: report.priority || "LOW",
        date: report.reactionDate,
        status: report.reviewStatus,
      }));
      reportsEmpty.textContent = "No reports match the selected filters. Clear filters to see stored reports.";
      reportNavCount.textContent = String(storedReports.length);
      populateFilters();
      applyFilters();
    } catch (error) {
      reportsEmpty.textContent = error.message;
      reportsEmpty.hidden = false;
      filteredCount.textContent = "Unavailable";
      showToast(error.message);
    }
  }

  [medicineFilter, monthFilter, priorityFilter].forEach((filter) => filter.addEventListener("change", applyFilters));
  document.getElementById("clear-filters").addEventListener("click", () => {
    medicineFilter.value = "";
    monthFilter.value = "";
    priorityFilter.value = "";
    applyFilters();
  });

  initializeCharts();
  applyFilters();
  loadReports();
});
