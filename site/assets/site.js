// The hero sky follows the visitor's local time: day, dusk (around sunrise and sunset) or night.
(function () {
  var h = new Date().getHours();
  var cls = h >= 20 || h < 6 ? "night" : (h >= 17 || h < 8 ? "dusk" : "");
  if (cls) document.documentElement.classList.add(cls);
  // At night, lead with the darker screenshots so the page isn't a bright daytime screen.
  if (cls === "night") document.querySelectorAll("img[data-night]").forEach(function (img) {
    img.src = img.getAttribute("data-night");
  });
})();

// Keeps the download buttons current between site builds: asks GitHub for the latest release
// and updates the links if a newer one is out. If the request fails, the built links stay.
(function () {
  var buttons = document.querySelectorAll("[data-latest-apk]");
  if (!buttons.length) return;
  var repo = "lionblaze55/aquilo";
  fetch("https://api.github.com/repos/" + repo + "/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (rel) {
      if (!rel) return;
      var apk = (rel.assets || []).filter(function (a) { return /\.apk$/.test(a.name); })[0];
      if (!apk) return;
      var version = rel.tag_name.replace(/^v/, "");
      var size = (apk.size / 1048576).toFixed(1) + " MB";
      var d = new Date(rel.published_at);
      var date = d.toLocaleDateString("en-US", { month: "long", day: "numeric", year: "numeric" });
      buttons.forEach(function (b) {
        b.href = apk.browser_download_url;
        var v = b.querySelector("[data-latest-version]");
        if (v) v.textContent = version; else b.textContent = "Download " + version;
      });
      document.querySelectorAll("[data-latest-meta]").forEach(function (m) {
        m.textContent = "APK · " + size + " · " + date;
      });
    })
    .catch(function () {});
})();
