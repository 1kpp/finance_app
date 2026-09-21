package com.example.budget.data.db

/**
 * Mirrors [demo/bot/defaults.py] for first-time bootstrap of the single local user.
 */
object DefaultData {
    val expenseCategories: List<String> = listOf(
        "Продукты",
        "Развлечения",
        "Транспорт",
        "Еда вне дома",
        "Такси",
        "Илья",
        "Доставка",
        "Ипотека",
        "Подарки",
        "Подписки",
        "Настя",
        "Миша",
        "Кальяна",
        "Дом. хозяйство",
        "Связь",
        "Здоровье",
        "Налоги",
        "Спорт",
        "Отдых",
        "Интернет"
    )

    val incomeCategories: List<String> = listOf(
        "Зарплата",
        "Проценты",
        "Возврат",
        "Кэшбек",
        "Подарок",
        "Инвестиции"
    )

    val tags: List<String> = listOf(
        "Дет. сад",
        "Бассейн Миша",
        "Бассейн Илья",
        "Гимнастика Илья",
        "Зп Альфа",
        "Зп нотикс",
        "Деливери",
        "Самокат",
        "Лавка",
        "Пекарня",
        "Фрукты/овощи",
        "Спорт"
    )
}
