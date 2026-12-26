const STORAGE_KEY = "digitalNoticeBoardNotices";

function loadNotices() {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    return saved ? JSON.parse(saved) : [];
  } catch (error) {
    console.error("Could not load notices:", error);
    return [];
  }
}

let notices = loadNotices();

function saveNotices() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(notices));
  } catch (error) {
    console.error("Could not save notices:", error);
    alert("The notice could not be saved in this browser.");
  }
}

function makeElement(tag, className, text) {
  const element = document.createElement(tag);

  if (className) element.className = className;
  if (text) element.textContent = text;

  return element;
}

function formatDate(dateString) {
  if (!dateString) return "";

  const date = new Date(`${dateString}T00:00:00`);
  return Number.isNaN(date.getTime())
    ? dateString
    : date.toLocaleDateString();
}

function createNoticeCard(notice, includeDeleteButton = false) {
  const card = makeElement(
    "article",
    notice.pinned ? "notice-card pinned" : "notice-card"
  );

  const title = makeElement("h3", "", notice.title);
  const description = makeElement("p", "", notice.description);
  const category = makeElement("p", "category", `Category: ${notice.category}`);
  const date = makeElement("p", "date", `Date: ${formatDate(notice.date)}`);

  card.append(title, description, category, date);

  if (notice.pinned) {
    card.append(makeElement("p", "pinned-label", "📌 Important"));
  }

  if (includeDeleteButton) {
    const deleteButton = makeElement("button", "delete-notice", "Delete");
    deleteButton.type = "button";
    deleteButton.dataset.noticeId = notice.id;
    card.append(deleteButton);
  }

  return card;
}

function renderNoticeBoard() {
  const container = document.getElementById("notices");
  if (!container) return;

  const searchInput = document.getElementById("search");
  const categorySelect = document.getElementById("category");

  const searchTerm = searchInput?.value.trim().toLowerCase() || "";
  const selectedCategory = categorySelect?.value || "All";

  const filteredNotices = notices
    .filter((notice) => {
      const matchesSearch =
        notice.title.toLowerCase().includes(searchTerm) ||
        notice.description.toLowerCase().includes(searchTerm);

      const matchesCategory =
        selectedCategory === "All" ||
        notice.category === selectedCategory;

      return matchesSearch && matchesCategory;
    })
    .sort((a, b) => Number(b.pinned) - Number(a.pinned));

  container.replaceChildren();

  if (filteredNotices.length === 0) {
    container.append(
      makeElement("p", "empty-message", "No announcements found.")
    );
    return;
  }

  filteredNotices.forEach((notice) => {
    container.append(createNoticeCard(notice));
  });
}

function renderAdminNotices() {
  const container = document.getElementById("admin-notices");
  if (!container) return;

  container.replaceChildren();

  if (notices.length === 0) {
    container.append(makeElement("p", "empty-message", "No notices yet."));
    return;
  }

  [...notices]
    .sort((a, b) => Number(b.pinned) - Number(a.pinned))
    .forEach((notice) => {
      container.append(createNoticeCard(notice, true));
    });
}

const searchInput = document.getElementById("search");
const categorySelect = document.getElementById("category");

searchInput?.addEventListener("input", renderNoticeBoard);
categorySelect?.addEventListener("change", renderNoticeBoard);

const noticeForm = document.getElementById("notice-form");

noticeForm?.addEventListener("submit", (event) => {
  event.preventDefault();

  const formData = new FormData(noticeForm);

  const notice = {
    id: crypto.randomUUID
      ? crypto.randomUUID()
      : String(Date.now()),
    title: String(formData.get("title")).trim(),
    description: String(formData.get("description")).trim(),
    category: String(formData.get("category")),
    date: String(formData.get("date")),
    pinned: formData.get("pinned") === "on"
  };

  notices.unshift(notice);
  saveNotices();
  noticeForm.reset();
  renderAdminNotices();
});

document.getElementById("admin-notices")?.addEventListener("click", (event) => {
  const button = event.target.closest(".delete-notice");
  if (!button) return;

  notices = notices.filter((notice) => notice.id !== button.dataset.noticeId);
  saveNotices();
  renderAdminNotices();
});

renderNoticeBoard();
renderAdminNotices();
