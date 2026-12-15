// Khi chạy "npm start", chuyển /api sang backend Spring Boot trên máy này nên không cần mở CORS.
const port = process.env.KTX_API_PORT || '8080';

module.exports = {
  '/api': { target: `http://localhost:${port}`, secure: false },
};
