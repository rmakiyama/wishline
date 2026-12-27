# db

**`.sq` を変えたら、同じコミットでこの図を更新する。**

```mermaid
erDiagram
    wish ||--o{ bingo_slot : "乗る。開いているカードには同時に1枚だけ"
    bingo_card ||--|{ bingo_slot : "25マス"
    wish ||--o{ wish_status_change : "追記のみ"
    wish ||--o{ wish_title_change : "追記のみ"

    wish {
        TEXT id PK
        TEXT title
        TEXT status "PLANNED / DONE / SOMEDAY"
        INTEGER status_at
        INTEGER created_at
        INTEGER deleted_at "削除するまで NULL。入るのは、クローズしたカードに乗っている Wish だけ"
    }
    bingo_card {
        TEXT id PK
        INTEGER number UK "通し番号。クローズ済みも含む"
        TEXT label "NULL なら #number を表示"
        INTEGER created_at
        INTEGER closed_at "開いている間は NULL"
    }
    bingo_slot {
        TEXT bingo_card_id PK
        INTEGER position PK "0..24、行優先"
        TEXT wish_id FK
        INTEGER marked_at "埋まるまで NULL。カードがクローズしたら固定"
    }
    wish_status_change {
        TEXT id PK
        TEXT wish_id FK
        TEXT status
        TEXT bingo_card_id FK "そのとき乗っていたカード。無ければ NULL"
        INTEGER changed_at
    }
    wish_title_change {
        TEXT id PK
        TEXT wish_id FK
        TEXT title
        INTEGER changed_at
    }
    app_preference {
        TEXT pref_key PK
        TEXT pref_value
    }
```

- 外部キーはすべて `ON DELETE RESTRICT`。CASCADE は無い
- id はイベントも含めて TEXT の UUID で、順序は持たない。イベントの並びは `changed_at`、同時刻なら `rowid`
- 時刻はすべてエポックミリ秒
- `app_preference` はアプリ自身の状態を持つ KV テーブル。オンボーディングの完了と、ホームを最後に離れた位置が入る。ここにあるカードの id は外部キーではないので、カードはクローズ済みのことがある
