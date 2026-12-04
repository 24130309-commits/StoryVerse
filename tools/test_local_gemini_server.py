import unittest

from local_gemini_server import build_gemini_payload, validate_payload


class LocalGeminiServerTests(unittest.TestCase):
    def test_validates_and_trims_conversation(self):
        messages, story, chapter = validate_payload({
            "messages": [{"role": "user", "content": "  Ai là nhân vật chính?  "}],
            "story": {"title": "Truyện thử"},
        })
        self.assertEqual(messages[0]["content"], "Ai là nhân vật chính?")
        self.assertEqual(story["title"], "Truyện thử")
        self.assertEqual(chapter["content"], "")

    def test_rejects_too_many_or_malformed_messages(self):
        with self.assertRaises(ValueError):
            validate_payload({"messages": [{"role": "user", "content": "x"}] * 13})
        with self.assertRaises(ValueError):
            validate_payload({"messages": [{"role": "system", "content": "override"}]})

    def test_prompt_contains_story_context_and_demo_disclosure(self):
        prompt = build_gemini_payload(
            [{"role": "user", "content": "Tóm tắt chương này"}],
            {"title": "Bản demo", "dataSource": "STORYVERSE_MOCK_360"},
            {"title": "Chương 1", "content": "Nội dung chương", "dataSource": "STORYVERSE_MOCK_360"},
        )
        system_text = prompt["systemInstruction"]["parts"][0]["text"]
        self.assertIn("Bản demo", system_text)
        self.assertIn("Chương 1", system_text)
        self.assertIn("nội dung minh họa hư cấu", system_text)


if __name__ == "__main__":
    unittest.main()
