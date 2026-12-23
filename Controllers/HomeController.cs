using System.Diagnostics;
using Microsoft.AspNetCore.Mvc;
using GameVault.Models;
using Microsoft.EntityFrameworkCore;
using GameVault.ViewModels;
using GameVault.Data;

namespace GameVault.Controllers;

public class HomeController : Controller
{

    private readonly ApplicationDbContext _context;

    public HomeController(ApplicationDbContext context)
    {
        _context = context;
    }

    public async Task<IActionResult> Index()
    {
        var myGames = _context.MyGames;

        var viewModel = new DashboardViewModel
        {
            TotalGames = await myGames.CountAsync(),

            CompletedGames = await myGames
                .CountAsync(m => m.CompletionPercentage == 100),

            InProgressGames = await myGames
                .CountAsync(m => m.CompletionPercentage > 0 &&
                                 m.CompletionPercentage < 100),

            AverageRating = (int)Math.Round(
                await myGames
                    .Where(m => m.MyRating.HasValue)
                    .AverageAsync(m => (decimal?)m.MyRating) ?? 0m,
                MidpointRounding.AwayFromZero),

            RecentlyAdded = await myGames
                .Include(m => m.Game)
                .OrderByDescending(m => m.DateAdded)
                .Take(4)
                .ToListAsync(),

            HighestRated = await myGames
                .Where(m => m.MyRating.HasValue)
                .Include(m => m.Game)
                .OrderByDescending(m => m.MyRating)
                .FirstOrDefaultAsync(),

            LowestRated = await myGames
                .Where(m => m.MyRating.HasValue)
                .Include(m => m.Game)
                .OrderBy(m => m.MyRating)
                .FirstOrDefaultAsync(),
        };

        return View(viewModel);
    }


    public IActionResult Privacy()
    {
        return View();
    }

    [ResponseCache(Duration = 0, Location = ResponseCacheLocation.None, NoStore = true)]
    public IActionResult Error()
    {
        return View(new ErrorViewModel { RequestId = Activity.Current?.Id ?? HttpContext.TraceIdentifier });
    }
}
