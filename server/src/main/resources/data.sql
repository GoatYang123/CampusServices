INSERT INTO app_settings (id, site_name, site_description, announcement, rules, registration_open, requests_open, votes_open, updated_at)
SELECT 1,
    '校园服务',
    'Campus services, all in one place.
校园服务，一站可达。',
    'Welcome to Campus Services. Access song requests and academic tools in one place.\n欢迎来到校园服务。点歌与成绩工具，一站直达。',
    '1. Sign in with your real name exactly as it appears on the student roster. / 学生须使用名单内的真实姓名登录。\n2. Each student may submit one song. / 每位学生仅可提交一首歌曲，请认真选择。\n3. Songs appear in Up Next only after administrator approval. / 歌曲经管理员审核通过后才会进入待播清单。\n4. Songs and messages must be appropriate for campus radio. / 歌曲与留言应健康文明，适合校园广播。\n5. You may vote once for each approved song; select again to cancel. / 每首待播歌曲每人可投一票，再次点击可取消。\n6. The station determines the final broadcast order. / 实际播放顺序由广播站根据安排确定。',
    TRUE,
    TRUE,
    TRUE,
    CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM app_settings WHERE id = 1);


INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '太咸', 0, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '太咸');
INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '太淡', 1, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '太淡');
INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '有腥味', 2, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '有腥味');
INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '有膻味', 3, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '有膻味');
INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '没熟', 4, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '没熟');
INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '有异味', 5, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '有异味');
INSERT INTO cafeteria_comment_phrases (content, item_order, enabled) SELECT '有异物', 6, TRUE WHERE NOT EXISTS (SELECT 1 FROM cafeteria_comment_phrases WHERE content = '有异物');
