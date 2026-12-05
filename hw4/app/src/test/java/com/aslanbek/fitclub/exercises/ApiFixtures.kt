package com.aslanbek.fitclub.exercises

object ApiFixtures {

    val categories = """
        {
          "count": 3,
          "next": null,
          "previous": null,
          "results": [
            { "id": 11, "name": "Chest" },
            { "id": 10, "name": "Abs" },
            { "id": 15, "name": "Cardio" }
          ]
        }
    """.trimIndent()

    private val crunches = """
        {
          "id": 91,
          "uuid": "b186f1f8-4957-44dc-bf30-d0b00064ce6f",
          "created": "2023-08-06T10:17:17.349574+02:00",
          "category": { "id": 10, "name": "Abs" },
          "muscles": [ { "id": 14, "name": "Obliquus externus abdominis", "name_en": "Obliques", "is_front": true,
                         "image_url_main": "https://wger.de/static/images/muscles/main/muscle-14.svg" },
                       { "id": 6, "name": "Rectus abdominis", "name_en": "", "is_front": true } ],
          "muscles_secondary": [ { "id": 3, "name": "Serratus anterior", "name_en": "", "is_front": true } ],
          "equipment": [ { "id": 4, "name": "Gym mat" } ],
          "license": { "id": 2, "full_name": "Creative Commons Attribution Share Alike 4", "short_name": "CC-BY-SA 4", "url": "https://creativecommons.org/licenses/by-sa/4.0/deed.en" },
          "license_author": "wger.de",
          "images": [
            { "id": 2, "uuid": "x", "exercise": 91, "image": "https://wger.de/media/exercise-images/91/Crunches-2.png", "is_main": false, "style": "1",
              "thumbnails": null },
            { "id": 1, "uuid": "y", "exercise": 91, "image": "https://wger.de/media/exercise-images/91/Crunches-1.png", "is_main": true, "style": "1",
              "thumbnails": { "small": "https://wger.de/media/t/Crunches-1.small.png", "medium": "https://wger.de/media/t/Crunches-1.medium.png" } }
          ],
          "translations": [
            { "id": 1, "uuid": "d", "name": "Crunches", "exercise": 91,
              "description": "<p>Lie on your back.</p>", "language": 1, "aliases": [], "notes": [] },
            { "id": 2, "uuid": "e", "name": "Crunches ", "exercise": 91,
              "description": "<p>Lie on your back &amp; bend your knees.</p><ol><li>Lift your shoulders</li><li>Lower slowly</li></ol>",
              "language": 2, "aliases": [ { "id": 5, "uuid": "a", "alias": "Sit-up light" } ], "notes": [] }
          ],
          "variation_group": null,
          "videos": [],
          "author_history": ["wger.de"]
        }
    """.trimIndent()

    private val germanOnly = """
        {
          "id": 92,
          "category": { "id": 10, "name": "Abs" },
          "muscles": [], "muscles_secondary": [], "equipment": [], "images": [],
          "translations": [ { "id": 3, "name": "Bauchpresse", "description": null, "language": 1, "aliases": [] } ]
        }
    """.trimIndent()

    private val noName = """
        {
          "id": 93,
          "category": { "id": 10, "name": "Abs" },
          "muscles": [], "muscles_secondary": [], "equipment": [], "images": [],
          "translations": []
        }
    """.trimIndent()

    val exercise = crunches

    fun exercisePage(next: String?, count: Int = 45) = """
        {
          "count": $count,
          "next": ${next?.let { "\"$it\"" } ?: "null"},
          "previous": null,
          "results": [ $crunches, $germanOnly, $noName ]
        }
    """.trimIndent()

    val emptyPage = """{ "count": 0, "next": null, "previous": null, "results": [] }"""
}
