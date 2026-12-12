-- Until now the news came from sites in Japan, whatever it was about. Only news about Japan stays;
-- the site fetches new ones every 15 minutes.
DELETE FROM news_data
WHERE title IS NULL
   OR LOWER(title) NOT REGEXP 'japan|tokyo|kyoto|osaka|hokkaido|okinawa';
