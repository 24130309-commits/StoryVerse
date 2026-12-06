"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { isEligibleStory, normalize, rankStories, selectRelevantStories } = require("../catalog-context");

const published = (id, title, description = "") => ({
  id,
  data: { status: "published", title, description },
});

test("normalizes Vietnamese accents for catalog matching", () => {
  assert.equal(normalize("Đêm Ở Phía Bên Kia"), "dem o phia ben kia");
});

test("ranks catalog matches by the number of matching terms", () => {
  const stories = [
    published("one", "Giấc Mơ", "Một câu chuyện xa"),
    published("two", "Hành Trình Dưới Trăng", "Giấc mơ và hành trình"),
  ];
  assert.deepEqual(rankStories(stories, "hành trình giấc mơ").map((item) => item.id), ["two", "one"]);
});

test("keeps the current story in AI context even when the question omits its title", () => {
  const stories = [
    published("current", "Bên Kia Bầu Trời", "Một chuyến đi"),
    published("other", "Trinh Thám Đêm Mưa", "Vụ án bí ẩn"),
  ];
  const selected = selectRelevantStories(stories, "nhân vật chính là ai", "current", 5);
  assert.deepEqual(selected.map((item) => item.id), ["current"]);
});

test("does not include unpublished stories in AI context", () => {
  assert.equal(isEligibleStory({ status: "draft", title: "Bản nháp" }), false);
  const stories = [
    published("published", "Ánh Trăng Xanh"),
    { id: "draft", data: { status: "draft", title: "Ánh Trăng Đỏ" } },
  ];
  assert.deepEqual(selectRelevantStories(stories, "ánh trăng", null, 5).map((item) => item.id), ["published"]);
});

test("respects the maximum number of story sources", () => {
  const stories = Array.from({ length: 8 }, (_, index) =>
    published(`story-${index}`, `Truyện Phiêu Lưu ${index}`));
  assert.equal(selectRelevantStories(stories, "truyện phiêu lưu", null, 3).length, 3);
});
