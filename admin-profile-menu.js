"use strict";

document.addEventListener("DOMContentLoaded", () => {
  const menu = document.getElementById("profile-menu");
  const triggers = [
    document.getElementById("profile-button"),
    document.getElementById("sidebar-profile-button"),
  ].filter(Boolean);
  const myProfileButton = document.getElementById("profile-menu-my-profile");
  const menuItems = Array.from(menu?.querySelectorAll('[role="menuitem"]') || []);
  let activeTrigger = null;

  if (!menu || triggers.length === 0) return;

  function closeMenu(restoreFocus = false) {
    menu.hidden = true;
    menu.style.left = "";
    menu.style.top = "";
    triggers.forEach((trigger) => trigger.setAttribute("aria-expanded", "false"));
    if (restoreFocus && activeTrigger) activeTrigger.focus();
    activeTrigger = null;
  }

  function positionMenu(trigger) {
    const triggerRect = trigger.getBoundingClientRect();
    const menuRect = menu.getBoundingClientRect();
    const margin = 8;
    let left = triggerRect.right - menuRect.width;
    let top = triggerRect.bottom + 6;

    left = Math.max(margin, Math.min(left, window.innerWidth - menuRect.width - margin));
    if (top + menuRect.height > window.innerHeight - margin) {
      top = triggerRect.top - menuRect.height - 6;
    }
    top = Math.max(margin, Math.min(top, window.innerHeight - menuRect.height - margin));

    menu.style.left = left + "px";
    menu.style.top = top + "px";
  }

  function toggleMenu(trigger) {
    if (!menu.hidden && activeTrigger === trigger) {
      closeMenu();
      return;
    }

    menu.hidden = false;
    activeTrigger = trigger;
    triggers.forEach((item) => item.setAttribute("aria-expanded", String(item === trigger)));
    positionMenu(trigger);
    menuItems[0]?.focus();
  }

  triggers.forEach((trigger) => {
    trigger.addEventListener("click", (event) => {
      event.stopPropagation();
      toggleMenu(trigger);
    });
  });

  document.addEventListener("click", (event) => {
    if (menu.hidden) return;
    if (menu.contains(event.target) || triggers.some((trigger) => trigger.contains(event.target))) return;
    closeMenu();
  });

  document.addEventListener("keydown", (event) => {
    if (menu.hidden) return;
    if (event.key === "Escape") {
      event.preventDefault();
      closeMenu(true);
      return;
    }
    if (!["ArrowDown", "ArrowUp", "Home", "End"].includes(event.key) || menuItems.length === 0) return;

    event.preventDefault();
    const currentIndex = menuItems.indexOf(document.activeElement);
    const nextIndex = event.key === "Home"
      ? 0
      : event.key === "End"
        ? menuItems.length - 1
        : (currentIndex + (event.key === "ArrowDown" ? 1 : -1) + menuItems.length) % menuItems.length;
    menuItems[nextIndex].focus();
  });

  window.addEventListener("resize", () => {
    if (!menu.hidden && activeTrigger) positionMenu(activeTrigger);
  });

  myProfileButton?.addEventListener("click", async () => {
    closeMenu();
    try {
      const user = await window.PharmaShieldApi.getCurrentUser();
      const toastRegion = document.getElementById("dashboard-toast");
      const message = "Signed in as " + user.fullName + " (" + user.role.replaceAll("_", " ") + ").";
      if (!toastRegion) {
        window.alert(message);
        return;
      }
      const toast = document.createElement("div");
      toast.className = "toast";
      toast.textContent = message;
      toastRegion.append(toast);
      window.setTimeout(() => toast.remove(), 3600);
    } catch (error) {
      const toastRegion = document.getElementById("dashboard-toast");
      if (!toastRegion) {
        window.alert(error.message);
        return;
      }
      const toast = document.createElement("div");
      toast.className = "toast";
      toast.setAttribute("role", "alert");
      toast.textContent = error.message;
      toastRegion.append(toast);
      window.setTimeout(() => toast.remove(), 3600);
    }
  });
});
